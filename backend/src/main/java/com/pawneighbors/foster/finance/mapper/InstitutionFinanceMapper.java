package com.pawneighbors.foster.finance.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.pawneighbors.foster.finance.model.FinancePeriod;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface InstitutionFinanceMapper {
    record Wallet(BigDecimal availableBalance, BigDecimal frozenBalance) {}
    record Institution(long id, String name) {}
    record Withdrawal(long id, long institutionId, String institutionName, BigDecimal amount, String status,
                      String reviewNote, LocalDateTime createdAt, LocalDateTime reviewedAt) {}
    record Entry(long id, String businessType, BigDecimal amount, BigDecimal availableAfter, BigDecimal frozenAfter,
                 long institutionId, String institutionName, Long orderId, String orderNo, String status,
                 LocalDateTime createdAt, Long withdrawalId, BigDecimal paidAmount, BigDecimal refundedAmount,
                 BigDecimal commissionAmount, BigDecimal institutionAmount, Integer ruleVersion, String reviewNote) {}
    record Revenue(BigDecimal commissionAmount, BigDecimal institutionAmount, long settlements) {}

    @Insert("""
            INSERT INTO institution_wallet (institution_id) VALUES (#{institution})
            ON DUPLICATE KEY UPDATE institution_id = institution_wallet.institution_id
            """)
    void ensureWallet(long institution);

    @Select("SELECT available_balance, frozen_balance FROM institution_wallet WHERE institution_id = #{institution}")
    Wallet wallet(long institution);

    @Select("SELECT available_balance, frozen_balance FROM institution_wallet WHERE institution_id = #{institution} FOR UPDATE")
    Wallet lockWallet(long institution);

    @Update("""
            UPDATE institution_wallet SET available_balance = #{available}, frozen_balance = #{frozen}
            WHERE institution_id = #{institution}
            """)
    void updateWallet(long institution, BigDecimal available, BigDecimal frozen);

    @Select("SELECT id FROM order_settlement WHERE order_id = #{order}")
    Long settled(long order);

    @Insert("""
            INSERT INTO order_settlement (order_id, institution_id, rule_version, paid_amount, refunded_amount,
                                          commission_amount, institution_amount)
            VALUES (#{order}, #{institution}, #{version}, #{paid}, #{refunded}, #{commission}, #{income})
            """)
    void insertSettlement(long order, long institution, int version, BigDecimal paid, BigDecimal refunded,
                          BigDecimal commission, BigDecimal income);

    @Insert("""
            INSERT INTO institution_wallet_ledger (institution_id, event_type, settlement_id, withdrawal_id,
                                                   amount, available_after, frozen_after)
            VALUES (#{institution}, #{type}, #{settlement,jdbcType=BIGINT}, #{withdrawal,jdbcType=BIGINT},
                    #{amount}, #{available}, #{frozen})
            """)
    void post(long institution, String type, Long settlement, Long withdrawal, BigDecimal amount,
              BigDecimal available, BigDecimal frozen);

    String WITHDRAWAL = """
            SELECT w.id, w.institution_id, i.name AS institution_name, w.amount, w.status, w.review_note,
                   w.created_at, w.reviewed_at
            FROM institution_withdrawal w JOIN institution i ON i.id = w.institution_id
            """;

    @Select(WITHDRAWAL + " WHERE w.id = #{id}")
    Withdrawal withdrawal(long id);

    @Select(WITHDRAWAL + " WHERE w.institution_id = #{institution} AND w.request_id = #{request} FOR UPDATE OF w")
    Withdrawal findRequest(long institution, String request);

    @Select(WITHDRAWAL + " WHERE w.id = #{id} FOR UPDATE OF w")
    Withdrawal lockWithdrawal(long id);

    @Insert("INSERT INTO institution_withdrawal (institution_id, request_id, amount) VALUES (#{institution}, #{request}, #{amount})")
    void insertWithdrawal(long institution, String request, BigDecimal amount);

    @Update("""
            UPDATE institution_withdrawal SET status = #{status}, reviewer_id = #{actor}, review_note = #{note},
                   reviewed_at = CURRENT_TIMESTAMP(3) WHERE id = #{id} AND status = 'PENDING'
            """)
    int review(long id, String status, long actor, String note);

    String DATES = """
            <if test="period.start != null">AND t.created_at &gt;= #{period.start}</if>
            <if test="period.end != null">AND t.created_at &lt; #{period.end}</if>
            """;

    @Select("<script> SELECT " + """
            t.id, t.event_type AS business_type, t.amount, t.available_after, t.frozen_after,
            t.institution_id, i.name AS institution_name, s.order_id, o.order_no,
            CASE WHEN t.event_type = 'WITHDRAWAL_REQUESTED' THEN w.status
                 WHEN t.event_type = 'WITHDRAWAL_APPROVED' THEN 'APPROVED'
                 WHEN t.event_type = 'WITHDRAWAL_REJECTED' THEN 'REJECTED' ELSE 'COMPLETED' END AS status,
            t.created_at, t.withdrawal_id, s.paid_amount, s.refunded_amount, s.commission_amount,
            s.institution_amount, s.rule_version, w.review_note
            FROM institution_wallet_ledger t JOIN institution i ON i.id = t.institution_id
            LEFT JOIN order_settlement s ON s.id = t.settlement_id
            LEFT JOIN foster_order o ON o.id = s.order_id
            LEFT JOIN institution_withdrawal w ON w.id = t.withdrawal_id
            WHERE t.institution_id = #{institution}
            <if test="orderNo != ''">AND LOCATE(LOWER(#{orderNo}), LOWER(o.order_no)) &gt; 0</if>
            """ + DATES + " ORDER BY t.created_at DESC, t.id DESC </script>")
    IPage<Entry> ledger(IPage<Entry> page, long institution, FinancePeriod period, String orderNo);

    String SETTLEMENT_FILTER = """
            WHERE 1 = 1
            <if test="institution != null">AND t.institution_id = #{institution}</if>
            """ + DATES;

    @Select("<script>" + """
            SELECT t.id, 'PLATFORM_COMMISSION' AS business_type, t.commission_amount AS amount,
                   NULL AS available_after, NULL AS frozen_after, t.institution_id,
                   i.name AS institution_name, t.order_id, o.order_no, 'COMPLETED' AS status, t.created_at,
                   NULL AS withdrawal_id, t.paid_amount, t.refunded_amount, t.commission_amount, t.institution_amount,
                   t.rule_version, NULL AS review_note
            FROM order_settlement t JOIN institution i ON i.id = t.institution_id JOIN foster_order o ON o.id = t.order_id
            """ + SETTLEMENT_FILTER + " ORDER BY t.created_at DESC, t.id DESC </script>")
    IPage<Entry> commissions(IPage<Entry> page, Long institution, FinancePeriod period);

    @Select("<script>" + """
            SELECT COALESCE(SUM(t.commission_amount), 0.00) AS commission_amount,
                   COALESCE(SUM(t.institution_amount), 0.00) AS institution_amount, COUNT(*) AS settlements
            FROM order_settlement t
            """ + SETTLEMENT_FILTER + "</script>")
    Revenue revenue(Long institution, FinancePeriod period);

    @Select("<script>" + """
            SELECT t.id, t.institution_id, i.name AS institution_name, t.amount, t.status, t.review_note,
                   t.created_at, t.reviewed_at
            FROM institution_withdrawal t JOIN institution i ON i.id = t.institution_id
            WHERE 1 = 1
            <if test="institution != null">AND t.institution_id = #{institution}</if>
            <if test="status != null">AND t.status = #{status}</if>
            """ + DATES + " ORDER BY t.created_at DESC, t.id DESC </script>")
    IPage<Withdrawal> withdrawals(IPage<Withdrawal> page, Long institution, String status, FinancePeriod period);

    @Select("""
            SELECT id, name FROM institution i WHERE EXISTS (SELECT 1 FROM order_settlement s WHERE s.institution_id = i.id)
               OR EXISTS (SELECT 1 FROM institution_withdrawal w WHERE w.institution_id = i.id)
            ORDER BY name, id
            """)
    List<Institution> institutions();
}
