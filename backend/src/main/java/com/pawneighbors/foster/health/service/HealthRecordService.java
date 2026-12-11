package com.pawneighbors.foster.health.service;

import static com.pawneighbors.foster.booking.service.OrderQueryService.requireOrder;

import com.pawneighbors.foster.booking.mapper.OrderMapper;
import com.pawneighbors.foster.booking.model.OrderStatus;
import com.pawneighbors.foster.booking.service.OrderQueryService;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.common.mapper.GeneratedIdMapper;
import com.pawneighbors.foster.health.dto.HealthRecordRequest;
import com.pawneighbors.foster.health.dto.HealthRecordResponse;
import com.pawneighbors.foster.health.mapper.HealthRecordMapper;
import com.pawneighbors.foster.institution.service.InstitutionAccess;
import com.pawneighbors.foster.media.model.MediaPurpose;
import com.pawneighbors.foster.media.service.MediaService;
import com.pawneighbors.foster.notification.service.NotificationOutboxService;
import com.pawneighbors.foster.security.principal.CurrentActor;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class HealthRecordService {
    private final InstitutionAccess institutions;
    private final OrderMapper orders;
    private final OrderQueryService queries;
    private final HealthRecordMapper records;
    private final GeneratedIdMapper ids;
    private final MediaService media;
    private final NotificationOutboxService outbox;
    private final Clock clock;

    public HealthRecordService(InstitutionAccess institutions, OrderMapper orders, OrderQueryService queries,
                               HealthRecordMapper records, GeneratedIdMapper ids, MediaService media,
                               NotificationOutboxService outbox, Clock clock) {
        this.institutions = institutions;
        this.orders = orders;
        this.queries = queries;
        this.records = records;
        this.ids = ids;
        this.media = media;
        this.outbox = outbox;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<HealthRecordResponse> customerList(CurrentActor actor, long orderId) {
        queries.customerOrder(actor, orderId);
        return list(orderId);
    }

    @Transactional(readOnly = true)
    public List<HealthRecordResponse> institutionList(CurrentActor actor, long orderId) {
        queries.institutionOrder(actor, orderId);
        return list(orderId);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public HealthRecordResponse create(CurrentActor actor, long orderId, HealthRecordRequest request) {
        var order = requireOrder(orders.lockInstitution(orderId, institutions.memberInstitution(actor).id()));
        if (actor.isStaff()) institutions.lockMemberForWork(actor);
        if (order.checkedInAt() == null || (order.status() != OrderStatus.CHECKED_IN && order.status() != OrderStatus.REFUND_PENDING)) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT);
        }
        var zone = ZoneId.of(order.stayTimeZone());
        var firstDate = order.checkedInAt().atOffset(ZoneOffset.UTC).atZoneSameInstant(zone).toLocalDate();
        if (request.recordDate().isBefore(firstDate) || request.recordDate().isAfter(LocalDate.now(clock.withZone(zone)))) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        if (records.exists(orderId, request.recordDate())) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT);
        }
        List<Long> attachments = request.fileIds() == null ? List.of() : request.fileIds();
        if (attachments.size() > media.maxFilesPerRecord() || new HashSet<>(attachments).size() != attachments.size()) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        for (long id : attachments.stream().sorted().toList()) {
            media.requireOwnedUpload(actor.id(), id, MediaPurpose.HEALTH_RECORD);
            if (records.isAttached(id)) {
                throw new BusinessException(ErrorCode.STATE_CONFLICT);
            }
        }
        records.insert(orderId, actor.id(), request);
        long id = ids.lastInsertId();
        for (int i = 0; i < attachments.size(); i++) {
            records.attach(id, attachments.get(i), i);
        }
        if (request.abnormal()) {
            outbox.healthAbnormal(id, order.customerAccountId(), orderId);
        }
        return response(records.find(id));
    }

    private List<HealthRecordResponse> list(long orderId) {
        return records.list(orderId).stream().map(this::response).toList();
    }

    private HealthRecordResponse response(HealthRecordMapper.Row row) {
        var attachments = records.attachments(row.id()).stream().map(attachment -> new HealthRecordResponse.Attachment(
                Long.toString(attachment.fileId()), attachment.mimeType(), "/api/v1/media/" + attachment.fileId())).toList();
        return new HealthRecordResponse(Long.toString(row.id()), row.recordDate(), row.appetiteStatus(), row.energyStatus(),
                row.stoolStatus(), row.note(), row.abnormal(), row.createdAt().toInstant(ZoneOffset.UTC), attachments);
    }
}
