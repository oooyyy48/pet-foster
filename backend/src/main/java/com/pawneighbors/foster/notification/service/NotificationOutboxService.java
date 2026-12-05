package com.pawneighbors.foster.notification.service;

import com.pawneighbors.foster.notification.mapper.NotificationOutboxMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class NotificationOutboxService {
    private final NotificationOutboxMapper outbox;

    public NotificationOutboxService(NotificationOutboxMapper outbox) {
        this.outbox = outbox;
    }

    public void orderChanged(long historyId, long recipient, long orderId, String title, String content) {
        outbox.notifyOrder("order:history:" + historyId, recipient, "ORDER_STATUS", title, content, orderId);
    }

    public void healthAbnormal(long healthId, long customer, long orderId) {
        outbox.enqueue("health:abnormal:" + healthId, customer, "HEALTH_ABNORMAL", "宠物健康状态异常",
                "机构提交了一条异常健康记录，请查看订单健康记录。", "ORDER", orderId);
    }

    public void complaintOpened(long complaintId) {
        outbox.notifyComplaintAdmins("complaint:opened:" + complaintId, complaintId);
    }

    public void complaintUpdated(String key, long recipient, long complaintId, String title, String content) {
        outbox.enqueue("complaint:" + key, recipient, "COMPLAINT", title, content, "COMPLAINT", complaintId);
    }

    public void institutionSubmitted(long reviewId) {
        outbox.notifyAdministrators("institution-review:submitted:" + reviewId, "新机构审核申请",
                "有新的机构资料待审核。", reviewId);
    }

    public void institutionReviewed(long reviewId, long recipient, boolean approved) {
        outbox.notifyInstitution("institution-review:decided:" + reviewId, "机构审核结果",
                approved ? "机构审核已通过。" : "机构审核已驳回，请查看审核意见。", reviewId, recipient);
    }
}
