package com.pawneighbors.foster.finance.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.pawneighbors.foster.finance.entity.WalletLedgerEntry;
import com.pawneighbors.foster.finance.model.LedgerType;
import com.pawneighbors.foster.finance.model.TopupMethod;
import com.pawneighbors.foster.finance.model.FinancePeriod;
import java.util.List;
import java.math.BigDecimal;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface WalletLedgerMapper {
    String COLUMNS = """
            l.id, l.wallet_account_id, l.business_type, l.business_no, l.direction, l.amount, l.balance_after,
            l.order_id, l.refund_request_id, l.created_at, l.topup_method, o.institution_id, i.name AS institution_name, o.order_no
            """;
    String FROM = """
            FROM wallet_ledger l LEFT JOIN foster_order o ON o.id = l.order_id
            LEFT JOIN institution i ON i.id = o.institution_id
            """;

    @Select("SELECT " + COLUMNS + FROM + " WHERE l.business_type = #{type} AND l.business_no = #{number}")
    WalletLedgerEntry findByBusiness(LedgerType type, String number);

    @Select("SELECT " + COLUMNS + FROM + " WHERE l.order_id = #{orderId} AND l.business_type = 'ORDER_PAYMENT'")
    WalletLedgerEntry findPayment(long orderId);

    @Select("<script> SELECT " + COLUMNS + FROM + """
            WHERE l.wallet_account_id = #{walletId}
            <if test="institution != null">AND o.institution_id = #{institution}</if>
            <if test="period.start != null">AND l.created_at &gt;= #{period.start}</if>
            <if test="period.end != null">AND l.created_at &lt; #{period.end}</if>
            ORDER BY l.created_at DESC, l.id DESC </script>
            """)
    IPage<WalletLedgerEntry> list(IPage<WalletLedgerEntry> page, long walletId, FinancePeriod period, Long institution);

    @Select("""
            SELECT DISTINCT i.id, i.name FROM wallet_ledger l JOIN foster_order o ON o.id = l.order_id
            JOIN institution i ON i.id = o.institution_id WHERE l.wallet_account_id = #{walletId}
            ORDER BY i.name, i.id
            """)
    List<InstitutionFinanceMapper.Institution> institutions(long walletId);

    @Insert("""
            INSERT INTO wallet_ledger (wallet_account_id, business_type, business_no, direction, amount,
                                       balance_after, order_id, refund_request_id, topup_method)
            VALUES (#{walletId}, #{type}, #{number}, #{direction}, #{amount}, #{after},
                    #{orderId,jdbcType=BIGINT}, #{refundId,jdbcType=BIGINT}, #{method,jdbcType=VARCHAR})
            """)
    int insert(long walletId, LedgerType type, String number, String direction, BigDecimal amount, BigDecimal after,
               Long orderId, Long refundId, TopupMethod method);
}
