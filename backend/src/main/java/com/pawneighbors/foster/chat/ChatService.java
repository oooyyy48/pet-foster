package com.pawneighbors.foster.chat;

import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.common.web.RequestKeys;
import com.pawneighbors.foster.institution.service.InstitutionAccess;
import com.pawneighbors.foster.media.model.MediaPurpose;
import com.pawneighbors.foster.media.service.MediaService;
import com.pawneighbors.foster.security.principal.CurrentActor;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ChatService {
    private final JdbcTemplate db;
    private final ChatDirectory directory;
    private final InstitutionAccess access;
    private final MediaService media;
    private final ApplicationEventPublisher events;

    public ChatService(JdbcTemplate db, ChatDirectory directory, InstitutionAccess access,
                       MediaService media, ApplicationEventPublisher events) {
        this.db=db;
        this.directory=directory;
        this.access=access;
        this.media=media;
        this.events=events;
    }

    public record Send(String requestId,String content,Long fileId) {}
    public record Entry(String id,String channelId,boolean own,boolean mine,String senderName,
                        String requestId,String kind,String content,String fileId,Instant createdAt,
                        boolean read,boolean recalled) {}
    public record Change(String type, ChatDirectory.Channel channel, long actor, long messageId) {}

    private static final String SELECT = """
        SELECT m.*,a.nickname,f.file_id FROM order_message m JOIN account a ON a.id=m.sender_id
        LEFT JOIN chat_message_media f ON f.message_id=m.id WHERE m.channel_id=?
        """;

    private List<Entry> fetch(CurrentActor actor,ChatDirectory.Channel ch,String clause,Object... values) {
        List<Object> params=new ArrayList<>();
        params.add(ch.id());
        Collections.addAll(params,values);
        return db.query(SELECT+clause,(rs,n)->{
            long sender=rs.getLong("sender_id");
            boolean mine=sender==actor.id(), customer=actor.id()==ch.customer();
            boolean own=customer==(sender==ch.customer());
            boolean recalled=rs.getTimestamp("recalled_at")!=null;
            String name=!customer && own ? Objects.requireNonNullElse(rs.getString("nickname"),"机构成员") : null;
            return new Entry(rs.getString("id"),Long.toString(ch.id()),own,mine,name,
                    mine?rs.getString("client_message_id"):null,rs.getString("kind"),
                    recalled?null:rs.getString("content"),recalled?null:rs.getString("file_id"),
                    rs.getObject("created_at",LocalDateTime.class).toInstant(ZoneOffset.UTC),
                    rs.getTimestamp("read_at")!=null,recalled);
        },params.toArray());
    }

    public List<Entry> history(CurrentActor actor,long channel,Long before,Long after,Long around) {
        var ch=directory.require(actor,channel);
        if (before!=null && after!=null || around!=null && (before!=null || after!=null)) throw invalid();
        if (after!=null) return fetch(actor,ch," AND m.id>? ORDER BY m.id LIMIT 50",after);
        if (around!=null) {
            var rows=fetch(actor,ch," AND m.id<? ORDER BY m.id DESC LIMIT 15",around);
            Collections.reverse(rows);
            rows.addAll(fetch(actor,ch," AND m.id>=? ORDER BY m.id LIMIT 35",around));
            return rows;
        }
        return fetch(actor,ch," AND m.id<? ORDER BY m.id DESC LIMIT 50",
                before==null?Long.MAX_VALUE:before).reversed();
    }

    private ChatDirectory.Channel lock(CurrentActor actor,long channel) {
        if (actor.isStaff()) access.lockMemberForWork(actor);
        var ch=directory.require(actor,channel);
        db.queryForObject("SELECT id FROM chat_channel WHERE id=? FOR UPDATE",Long.class,channel);
        return ch;
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public Entry send(CurrentActor actor,long channel,Send request) {
        var ch=lock(actor,channel);
        String body=Objects.requireNonNullElse(request.content(),"").strip();
        if (request.requestId()==null || !request.requestId().matches(RequestKeys.FORMAT)
                || body.length()>1000 || body.isBlank()!=(request.fileId()!=null)) throw invalid();
        var existing=fetch(actor,ch," AND m.sender_id=? AND m.client_message_id=?",actor.id(),request.requestId());
        if (!existing.isEmpty()) {
            var entry=existing.getFirst();
            if (!entry.recalled() && (!body.equals(entry.content()) ||
                    !Objects.equals(Objects.toString(request.fileId(),null),entry.fileId()))) {
                throw new BusinessException(ErrorCode.REQUEST_CONFLICT);
            }
            return entry;
        }
        if (ch.orderId()==null) directory.requireOpen(ch.institution());
        if (request.fileId()!=null) {
            media.requireOwnedUpload(actor.id(),request.fileId(),MediaPurpose.CHAT_IMAGE);
            if (db.queryForObject("SELECT COUNT(*) FROM chat_message_media WHERE file_id=?",Long.class,
                    request.fileId())!=0) throw new BusinessException(ErrorCode.REQUEST_CONFLICT);
        }
        db.update("""
            INSERT INTO order_message(order_id,channel_id,sender_id,client_message_id,content,kind)
            VALUES(?,?,?,?,?,?)
            """,ch.orderId(),channel,actor.id(),request.requestId(),body,request.fileId()==null?"TEXT":"IMAGE");
        long id=db.queryForObject("SELECT LAST_INSERT_ID()",Long.class);
        if (request.fileId()!=null) db.update("INSERT INTO chat_message_media(message_id,file_id) VALUES(?,?)",
                id,request.fileId());
        events.publishEvent(new Change("CHAT_MESSAGE",ch,actor.id(),id));
        return fetch(actor,ch," AND m.id=?",id).getFirst();
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public void read(CurrentActor actor,long channel,List<Long> ids) {
        if (ids==null || ids.isEmpty() || ids.size()>100 || ids.stream().anyMatch(Objects::isNull)) throw invalid();
        var ch=lock(actor,channel);
        boolean customer=actor.id()==ch.customer();
        long latest=0;
        for (long id:ids) {
            int changed=db.update("""
                UPDATE order_message SET read_at=CURRENT_TIMESTAMP(3),reader_id=?
                WHERE channel_id=? AND id=? AND (sender_id=?)<>? AND read_at IS NULL AND recalled_at IS NULL
                """,actor.id(),channel,id,ch.customer(),customer);
            if (changed>0) latest=Math.max(latest,id);
        }
        if (latest==0) return;
        db.update("""
            INSERT INTO chat_read_state(channel_id,customer_side,message_id,reader_id) VALUES(?,?,?,?)
            ON DUPLICATE KEY UPDATE message_id=GREATEST(message_id,?),reader_id=?,read_at=CURRENT_TIMESTAMP(3)
            """,channel,customer,latest,actor.id(),latest,actor.id());
        events.publishEvent(new Change("CHAT_READ",ch,actor.id(),latest));
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public void recall(CurrentActor actor,long messageId) {
        Long channel=db.queryForObject("SELECT MAX(channel_id) FROM order_message WHERE id=? AND sender_id=?",
                Long.class,messageId,actor.id());
        if (channel==null) throw new BusinessException(ErrorCode.NOT_FOUND);
        var ch=lock(actor,channel);
        if (db.update("""
            UPDATE order_message SET recalled_at=CURRENT_TIMESTAMP(3),recalled_by=?
            WHERE id=? AND sender_id=? AND recalled_at IS NULL AND created_at>CURRENT_TIMESTAMP(3)-INTERVAL 2 MINUTE
            """,actor.id(),messageId,actor.id())==0) throw new BusinessException(ErrorCode.STATE_CONFLICT);
        events.publishEvent(new Change("CHAT_RECALLED",ch,actor.id(),messageId));
    }

    private BusinessException invalid() {
        return new BusinessException(ErrorCode.INVALID_REQUEST);
    }
}
