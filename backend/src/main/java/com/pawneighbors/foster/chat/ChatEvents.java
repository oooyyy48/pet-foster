package com.pawneighbors.foster.chat;

import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import java.security.Principal;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.event.TransactionalEventListener;

@Controller
public class ChatEvents {
    private static final Logger LOG=LoggerFactory.getLogger(ChatEvents.class);
    private final SimpMessagingTemplate broker;
    private final JdbcTemplate db;
    private final ChatService chat;
    private final ChatDirectory directory;

    public ChatEvents(SimpMessagingTemplate broker,JdbcTemplate db,ChatService chat,ChatDirectory directory) {
        this.broker=broker;
        this.db=db;
        this.chat=chat;
        this.directory=directory;
    }

    public record Notice(long account,String type) {}
    public record Command(String type,long channelId,String requestId,String content,Long fileId,List<Long> messageIds) {}

    @MessageMapping("/messages")
    @SendToUser(value="/queue/messages",broadcast=false)
    public Object handle(Command command,Principal principal) {
        if (!(principal instanceof SocketConfig.Identity user)) return null;
        var actor=user.actor();
        long started=System.nanoTime();
        try {
            if (actor.role() == com.pawneighbors.foster.account.model.AccountRole.ADMIN) {
                throw new BusinessException(ErrorCode.FORBIDDEN);
            }
            switch (command.type()) {
                case "CHAT_SEND" -> {
                    var entry=chat.send(actor,command.channelId(),new ChatService.Send(command.requestId(),
                            command.content(),command.fileId()));
                    return Map.of("type","CHAT_ACK","requestId",entry.requestId(),"entry",entry);
                }
                case "CHAT_READ" -> chat.read(actor,command.channelId(),command.messageIds());
                case "TYPING" -> push(new ChatService.Change("TYPING",
                        directory.require(actor,command.channelId()),actor.id(),0));
                default -> throw new BusinessException(ErrorCode.INVALID_REQUEST);
            }
            return null;
        } catch (RuntimeException failure) {
            var code=failure instanceof BusinessException b?b.code():ErrorCode.INTERNAL_ERROR;
            LOG.warn("Chat command failed: {} ({})", code, failure.getClass().getSimpleName());
            return Map.of("type","ERROR","requestId",command.requestId()==null?"":command.requestId(),
                    "code",code.name(),"message",code.message());
        } finally {
            LOG.debug("Chat processing time {} ms",(System.nanoTime()-started)/1000000);
        }
    }

    private void signal(long account,Object event) {
        broker.convertAndSendToUser(Long.toString(account),"/queue/messages",event);
    }

    @TransactionalEventListener
    public void notice(Notice event) {
        signal(event.account(),Map.of("type",event.type()));
        signal(event.account(),Map.of("type","UNREAD_COUNT"));
    }

    @TransactionalEventListener
    public void push(ChatService.Change event) {
        var channel=event.channel();
        boolean typing=event.type().equals("TYPING");
        boolean fromCustomer=channel.customer()==event.actor();
        var payload=Map.of("type",event.type(),"channelId",Long.toString(channel.id()),
                "conversationId",Long.toString(channel.conversation()),"messageId",Long.toString(event.messageId()));
        if (!typing || !fromCustomer) signal(channel.customer(),payload);
        if (!typing || fromCustomer) {
            var members=db.queryForList("""
                SELECT a.id FROM institution i JOIN account a ON a.id=i.owner_account_id OR a.staff_institution_id=i.id
                WHERE i.id=? AND a.status='ACTIVE' AND NOT a.staff_disabled AND a.staff_temp_password_expires_at IS NULL
                """,Long.class,channel.institution());
            members.forEach(id->signal(id,payload));
        }
    }
}
