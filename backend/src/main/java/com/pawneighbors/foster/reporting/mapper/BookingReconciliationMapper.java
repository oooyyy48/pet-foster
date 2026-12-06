package com.pawneighbors.foster.reporting.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface BookingReconciliationMapper {
    record Discrepancies(long capacityDays, long customerWallets, long missingPayments,
                         long missingRefunds, long settlementAmounts, long missingSettlements,
                         long overdueConfirmations, long queuedNotifications, long retriedNotifications,
                         Long oldestQueuedNotificationSeconds) {
    }

    @Select("""
            SELECT
              (SELECT COUNT(*) FROM service_capacity_day d
                  WHERE d.reserved <> COALESCE((SELECT SUM(h.quantity) FROM order_capacity_day h
                      WHERE h.capacity_day_id = d.id AND h.status IN ('HELD', 'CONSUMED')), 0)) AS capacity_days,
              (SELECT COUNT(*) FROM wallet_account w
                  WHERE w.balance <> COALESCE((SELECT SUM(CASE WHEN l.direction = 'CREDIT' THEN l.amount ELSE -l.amount END)
                      FROM wallet_ledger l WHERE l.wallet_account_id = w.id), 0)) AS customer_wallets,
              (SELECT COUNT(*) FROM foster_order o WHERE o.paid_at IS NOT NULL
                  AND NOT EXISTS (SELECT 1 FROM wallet_ledger l JOIN wallet_account w ON w.id = l.wallet_account_id
                      WHERE l.order_id = o.id AND l.business_type = 'ORDER_PAYMENT'
                        AND l.amount = o.total_amount AND w.account_id = o.customer_account_id)) AS missing_payments,
              (SELECT COUNT(*) FROM refund_request r WHERE r.status = 'APPROVED'
                  AND NOT EXISTS (SELECT 1 FROM wallet_ledger l JOIN wallet_account w ON w.id = l.wallet_account_id
                      WHERE l.refund_request_id = r.id AND l.business_type = 'ORDER_REFUND'
                        AND l.amount = r.approved_amount AND w.account_id = r.applicant_account_id)) AS missing_refunds,
              (SELECT COUNT(*) FROM order_settlement s JOIN foster_order o ON o.id = s.order_id
                  WHERE s.paid_amount <> o.total_amount OR s.institution_id <> o.institution_id
                    OR s.refunded_amount <> COALESCE((SELECT SUM(r.approved_amount) FROM refund_request r
                        WHERE r.order_id = o.id AND r.status = 'APPROVED'), 0)) AS settlement_amounts,
              (SELECT COUNT(*) FROM foster_order o WHERE o.status IN ('COMPLETED', 'REFUNDED')
                  AND o.commission_rule_version IS NOT NULL
                  AND NOT EXISTS (SELECT 1 FROM order_settlement s WHERE s.order_id = o.id)) AS missing_settlements,
              (SELECT COUNT(*) FROM foster_order WHERE status = 'PENDING_CONFIRMATION'
                  AND confirmation_deadline_at <= UTC_TIMESTAMP(3)) AS overdue_confirmations,
              (SELECT COUNT(*) FROM notification_outbox WHERE status = 'PENDING') AS queued_notifications,
              (SELECT COUNT(*) FROM notification_outbox WHERE status = 'PENDING' AND attempts > 0) AS retried_notifications,
              (SELECT TIMESTAMPDIFF(SECOND, MIN(created_at), UTC_TIMESTAMP(3))
                  FROM notification_outbox WHERE status = 'PENDING') AS oldest_queued_notification_seconds
            """)
    Discrepancies findDiscrepancies();
}
