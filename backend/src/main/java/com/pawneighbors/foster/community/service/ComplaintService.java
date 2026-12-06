package com.pawneighbors.foster.community.service;

import org.springframework.security.access.prepost.PreAuthorize;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.admin.service.AdminAuditService;
import com.pawneighbors.foster.booking.service.OrderQueryService;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.common.mapper.GeneratedIdMapper;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.community.dto.ComplaintRequests;
import com.pawneighbors.foster.community.dto.ComplaintResponse;
import com.pawneighbors.foster.community.mapper.ComplaintMapper;
import com.pawneighbors.foster.community.model.ComplaintStatus;
import com.pawneighbors.foster.institution.service.InstitutionAccess;
import com.pawneighbors.foster.notification.service.NotificationOutboxService;
import com.pawneighbors.foster.security.principal.CurrentActor;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
public class ComplaintService {
    private final ComplaintMapper complaints;
    private final OrderQueryService orders;
    private final InstitutionAccess institutions;
    private final GeneratedIdMapper ids;
    private final NotificationOutboxService outbox;
    private final AdminAuditService audit;
    private final ObjectMapper json;

    public ComplaintService(ComplaintMapper complaints, OrderQueryService orders,
                            InstitutionAccess institutions, GeneratedIdMapper ids, NotificationOutboxService outbox,
                            AdminAuditService audit, ObjectMapper json) {
        this.complaints = complaints;
        this.orders = orders;
        this.institutions = institutions;
        this.ids = ids;
        this.outbox = outbox;
        this.audit = audit;
        this.json = json;
    }

    @Transactional
    public ComplaintResponse.Detail open(CurrentActor actor, long orderId, ComplaintRequests.Create request) {
        var order = orders.customerOrder(actor, orderId);
        complaints.create(orderId, actor.id(), request.category(), request.description());
        long id = ids.lastInsertId();
        var owner = institutions.ownerAccountId(order.institutionId());
        outbox.complaintUpdated("opened:" + id, owner, id, "收到新的投诉", "有一条订单投诉需要处理。");
        outbox.complaintOpened(id);
        return detail(find(id), false);
    }

    @Transactional(readOnly = true)
    public List<ComplaintResponse> customerList(CurrentActor actor, long orderId) {
        orders.customerOrder(actor, orderId);
        return complaints.listOrder(orderId, actor.id()).stream().map(ComplaintMapper.Row::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public ComplaintResponse.Detail customerDetail(CurrentActor actor, long id) {
        actor.requireRole(AccountRole.CUSTOMER);
        var complaint = find(id);
        actor.requireOwnership(complaint.openedBy());
        return detail(complaint, false);
    }

    @Transactional(readOnly = true)
    public PageResult<ComplaintResponse> institutionList(CurrentActor actor, ComplaintStatus status, long page, long size) {
        return page(complaints.listInstitution(new Page<>(page, size), institutions.getOwned(actor).id(), status));
    }

    @Transactional(readOnly = true)
    public ComplaintResponse.Detail institutionDetail(CurrentActor actor, long id) {
        var complaint = find(id);
        orders.institutionOrder(actor, complaint.orderId());
        return detail(complaint, false);
    }

    @Transactional
    public ComplaintResponse.Detail institutionResponse(CurrentActor actor, long id, ComplaintRequests.Comment request) {
        var initial = find(id);
        orders.institutionOrder(actor, initial.orderId());
        var complaint = lockOpen(id);
        complaints.append(id, actor.id(), "INSTITUTION_RESPONSE", request.content(), null, null);
        long entry = ids.lastInsertId();
        outbox.complaintUpdated("entry:" + entry, complaint.openedBy(), id, "机构已回复投诉", "请查看机构提交的说明。");
        return detail(complaint, false);
    }

    public PageResult<ComplaintResponse> adminList(CurrentActor actor, ComplaintStatus status, boolean unresolved,
                                                      long page, long size) {
        actor.requireRole(AccountRole.ADMIN);
        if (unresolved && status != null) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        return page(complaints.listAdmin(new Page<>(page, size), status, unresolved));
    }

    @Transactional(readOnly = true)
    public ComplaintResponse.Detail adminDetail(CurrentActor actor, long id) {
        actor.requireRole(AccountRole.ADMIN);
        return detail(find(id), true);
    }

    @Transactional
    public ComplaintResponse.Detail adminNote(CurrentActor actor, long id, ComplaintRequests.Comment request) {
        actor.requireRole(AccountRole.ADMIN);
        var complaint = lockOpen(id);
        complaints.append(id, actor.id(), "ADMIN_NOTE", request.content(), null, null);
        return detail(complaint, true);
    }

    @Transactional
    @PreAuthorize("@adminPermissionService.canOperate(#actor, 'COMPLAINT_RESOLUTION')")
    public ComplaintResponse.Detail decide(CurrentActor actor, long id, ComplaintRequests.Decision request) {
        actor.requireRole(AccountRole.ADMIN);
        var complaint = lockOpen(id);
        var next = request.status();
        if (next == ComplaintStatus.OPEN || next == complaint.status()) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT);
        }
        if (next.closed()) {
            complaints.close(id, next, actor.id(), request.reason());
        } else {
            complaints.progress(id);
        }
        complaints.append(id, actor.id(), "STATUS_CHANGE", request.reason(), complaint.status(), next);
        long entry = ids.lastInsertId();
        audit.append(actor, "COMPLAINT_STATUS_CHANGED", "COMPLAINT", id, request.reason(),
                json.createObjectNode().put("before", complaint.status().name()).put("after", next.name()));
        outbox.complaintUpdated("entry:" + entry, complaint.openedBy(), id, "投诉处理进展", "请查看投诉工单的最新状态。");
        return detail(find(id), true);
    }

    private ComplaintMapper.Row find(long id) {
        var complaint = complaints.find(id);
        if (complaint == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        return complaint;
    }

    private ComplaintMapper.Row lockOpen(long id) {
        var complaint = complaints.lock(id);
        if (complaint == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        if (complaint.status().closed()) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT);
        }
        return complaint;
    }

    private ComplaintResponse.Detail detail(ComplaintMapper.Row row, boolean internal) {
        return new ComplaintResponse.Detail(row.toResponse(), complaints.history(row.id(), internal).stream()
                .map(ComplaintMapper.Entry::toResponse).toList());
    }

    private PageResult<ComplaintResponse> page(IPage<ComplaintMapper.Row> page) {
        return new PageResult<>(page.getRecords().stream().map(ComplaintMapper.Row::toResponse).toList(),
                page.getTotal(), page.getCurrent(), page.getSize());
    }
}
