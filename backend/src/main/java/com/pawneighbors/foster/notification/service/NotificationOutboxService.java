package com.pawneighbors.foster.notification.service;

import com.pawneighbors.foster.notification.mapper.NotificationOutboxMapper;
import org.springframework.stereotype.Service;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class NotificationOutboxService {
    private final NotificationOutboxMapper outbox;

    private final ApplicationEventPublisher events;
    public NotificationOutboxService(NotificationOutboxMapper outbox, ApplicationEventPublisher events) {
        this.events = events;
        this.outbox = outbox;
    }

    public void orderChanged(long historyId, long recipient, long orderId, String title, String content) {
        events.publishEvent(new Queued());
        outbox.notifyOrder("order:history:" + historyId, recipient, "ORDER_STATUS", title, content, orderId);
    }

    public void healthAbnormal(long healthId, long customer, long orderId) {
        events.publishEvent(new Queued());
        outbox.enqueue("health:abnormal:" + healthId, customer, "HEALTH_ABNORMAL", "宠物健康状态异常",
                "机构提交了一条异常健康记录，请查看订单健康记录。", "ORDER", orderId);
    }

    public void complaintOpened(long complaintId) {
        events.publishEvent(new Queued());
        outbox.notifyComplaintAdmins("complaint:opened:" + complaintId, complaintId);
    }

    public void complaintUpdated(String key, long recipient, long complaintId, String title, String content) {
        events.publishEvent(new Queued());
        outbox.enqueue("complaint:" + key, recipient, "COMPLAINT", title, content, "COMPLAINT", complaintId);
    }

    public void institutionSubmitted(long reviewId) {
        events.publishEvent(new Queued());
        outbox.notifyAdministrators("institution-review:submitted:" + reviewId, "新机构审核申请",
                "有新的机构资料待审核。", reviewId);
    }

    public void institutionReviewed(long reviewId, long recipient, boolean approved) {
        events.publishEvent(new Queued());
        outbox.notifyInstitution("institution-review:decided:" + reviewId, "机构审核结果",
                approved ? "机构审核已通过。" : "机构审核已驳回，请查看审核意见。", reviewId, recipient);
    }

    public void institutionLocationSubmitted(long reviewId) {
        events.publishEvent(new Queued());
        outbox.notifyAdministrators("institution-review:submitted:" + reviewId, "机构改址申请",
                "有新的机构改址申请待审核。", reviewId);
    }

    public void institutionLocationReviewed(long reviewId, long recipient, boolean approved) {
        events.publishEvent(new Queued());
        outbox.notifyInstitution("institution-review:decided:" + reviewId, "机构改址审核结果",
                approved ? "改址已通过，公开地址已更新。" : "改址未通过，仍按原址营业。请查看审核意见。", reviewId, recipient);
    }

    public void capacityWarning(String key, long recipient, long serviceId, String institutionName,
                                String serviceName, int bookableDays) {
        events.publishEvent(new Queued());
        outbox.enqueueOnce(key, recipient, "SERVICE_CAPACITY", "套餐档期不足",
                "机构「" + institutionName + "」的套餐「" + serviceName + "」未来 30 天仅有 " + bookableDays
                        + " 天可预订，请及时在日容量中开放日期。",
                "SERVICE_PACKAGE", serviceId);
    }

    public void reviewReceived(long reviewId, long recipient) {
        events.publishEvent(new Queued());
        outbox.notifyReview("review:received:" + reviewId, recipient, reviewId);
    }

    public void reviewReplied(long reviewId, long recipient, long orderId) {
        events.publishEvent(new Queued());
        outbox.notifyOrder("review:replied:" + reviewId, recipient, "REVIEW_REPLY", "机构已回复评价",
                "机构回复了你的寄养评价，请打开订单查看。", orderId);
    }

    public void reviewReported(long reportId, long reviewId) {
        events.publishEvent(new Queued());
        outbox.notifyReviewModerators("review:reported:" + reportId, reviewId);
    }

    public record Queued() {}
    public void fulfillment(long historyId,long orderId,String title,String content) {
        outbox.notifyStaff("order:history:"+historyId,orderId,title,content);
    }
}
