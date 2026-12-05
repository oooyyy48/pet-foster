package com.pawneighbors.foster.finance.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.common.mapper.GeneratedIdMapper;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.finance.dto.RefundResponse;
import com.pawneighbors.foster.finance.entity.RefundRequestEntity;
import com.pawneighbors.foster.finance.mapper.RefundRequestMapper;
import com.pawneighbors.foster.finance.model.RefundStatus;
import java.math.BigDecimal;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
public class RefundRequestService {
    private final RefundRequestMapper refunds;
    private final GeneratedIdMapper ids;
    private final ObjectMapper json;

    public RefundRequestService(RefundRequestMapper refunds, GeneratedIdMapper ids, ObjectMapper json) {
        this.refunds = refunds;
        this.ids = ids;
        this.json = json;
    }

    public RefundRequestEntity find(long id) {
        var request = refunds.find(id);
        if (request == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        return request;
    }

    public RefundRequestEntity findByRequest(long orderId, String requestId) {
        return refunds.findByRequest(orderId, requestId);
    }

    public RefundRequestEntity lock(long id) {
        return refunds.lock(id);
    }

    public List<RefundResponse> listOrder(long orderId) {
        return refunds.listOrder(orderId).stream().map(this::response).toList();
    }

    public PageResult<RefundResponse> queue(RefundStatus status, long page, long size) {
        var result = refunds.queue(new Page<>(page, size), status);
        return new PageResult<>(result.getRecords().stream().map(this::response).toList(), result.getTotal(), page, size);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public RefundRequestEntity create(RefundRequestEntity request) {
        refunds.insert(request);
        return find(ids.lastInsertId());
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public RefundRequestEntity decide(long id, RefundStatus status, long admin, String note, BigDecimal amount) {
        if (refunds.decide(id, status, admin, note, amount) != 1) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT);
        }
        return find(id);
    }

    public RefundResponse response(RefundRequestEntity row) {
        return new RefundResponse(Long.toString(row.id()), row.refundNo(), Long.toString(row.orderId()),
                Long.toString(row.applicantAccountId()), row.reason(), row.orderStatusBefore(),
                row.requestedAmount().toPlainString(), json.readTree(row.calculationSnapshot()),
                row.approvedAmount() == null ? null : row.approvedAmount().toPlainString(), row.status(),
                row.reviewerId() == null ? null : row.reviewerId().toString(),
                row.reviewedAt() == null ? null : row.reviewedAt().toInstant(ZoneOffset.UTC),
                row.reviewNote(), row.createdAt().toInstant(ZoneOffset.UTC));
    }
}
