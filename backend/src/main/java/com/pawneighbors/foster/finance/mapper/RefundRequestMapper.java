package com.pawneighbors.foster.finance.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.pawneighbors.foster.finance.entity.RefundRequestEntity;
import com.pawneighbors.foster.finance.model.RefundStatus;
import java.math.BigDecimal;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface RefundRequestMapper {
    String COLUMNS = """
            id, refund_no, order_id, applicant_account_id, request_id, reason, order_status_before,
            requested_amount, CAST(calculation_snapshot AS CHAR) AS calculation_snapshot,
            approved_amount, status, reviewer_id, reviewed_at, review_note, created_at
            """;

    @Select("SELECT " + COLUMNS + " FROM refund_request WHERE id = #{id}")
    RefundRequestEntity find(long id);

    @Select("SELECT " + COLUMNS + " FROM refund_request WHERE id = #{id} FOR UPDATE")
    RefundRequestEntity lock(long id);

    @Select("SELECT " + COLUMNS + " FROM refund_request WHERE order_id = #{orderId} AND request_id = #{requestId}")
    RefundRequestEntity findByRequest(long orderId, String requestId);

    @Select("SELECT " + COLUMNS + " FROM refund_request WHERE order_id = #{orderId} ORDER BY id DESC")
    List<RefundRequestEntity> listOrder(long orderId);

    @Select("SELECT " + COLUMNS + " FROM refund_request WHERE status = #{status} ORDER BY created_at, id")
    IPage<RefundRequestEntity> queue(IPage<RefundRequestEntity> page, RefundStatus status);

    @Insert("""
            INSERT INTO refund_request (refund_no, order_id, applicant_account_id, request_id, reason, order_status_before,
                                        requested_amount, calculation_snapshot)
            VALUES (#{refundNo}, #{orderId}, #{applicantAccountId}, #{requestId}, #{reason}, #{orderStatusBefore},
                    #{requestedAmount}, CAST(#{calculationSnapshot} AS JSON))
            """)
    int insert(RefundRequestEntity request);

    @Update("""
            UPDATE refund_request SET status = #{status}, reviewer_id = #{admin}, reviewed_at = CURRENT_TIMESTAMP(3),
                                      review_note = #{note}, approved_amount = #{amount,jdbcType=DECIMAL}
            WHERE id = #{id} AND status = 'PENDING'
            """)
    int decide(long id, RefundStatus status, long admin, String note, BigDecimal amount);
}
