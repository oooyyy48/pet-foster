package com.pawneighbors.foster.booking.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.pawneighbors.foster.booking.entity.FosterOrder;
import com.pawneighbors.foster.booking.model.OrderStatus;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface OrderMapper {
    record OrderNames(long orderId, String petName, String institutionName) {
    }

    String COLUMNS = """
            id, order_no, customer_account_id, institution_id, service_id, pet_id, create_request_id,
            check_in_date, check_out_date, stay_time_zone, pet_count, nights, service_name_snapshot,
            nightly_price_snapshot, total_amount, CAST(cancellation_rule_snapshot AS CHAR) AS cancellation_rule_snapshot,
            status, pay_deadline_at, paid_at, checked_in_at, checked_out_at, created_at
            """;

    @Select("SELECT " + COLUMNS + " FROM foster_order WHERE id = #{id}")
    FosterOrder find(long id);

    @Select("SELECT " + COLUMNS + " FROM foster_order WHERE id = #{id} FOR UPDATE")
    FosterOrder lock(long id);

    @Select("<script>SELECT " + COLUMNS + " FROM foster_order WHERE customer_account_id = #{customer} AND order_no IN "
            + "<foreach collection='numbers' item='number' open='(' separator=',' close=')'>#{number}</foreach></script>")
    List<FosterOrder> findCustomerByNumbers(long customer, List<String> numbers);

    @Select("SELECT " + COLUMNS + " FROM foster_order WHERE customer_account_id = #{customer}"
            + " ORDER BY created_at DESC, id DESC LIMIT 2")
    List<FosterOrder> findCustomerAssistantCandidates(long customer);

    @Select("SELECT " + COLUMNS + " FROM foster_order WHERE id = #{id} AND customer_account_id = #{customer}")
    FosterOrder findCustomer(long id, long customer);

    @Select("SELECT " + COLUMNS + " FROM foster_order WHERE id = #{id} AND customer_account_id = #{customer} FOR UPDATE")
    FosterOrder lockCustomer(long id, long customer);

    @Select("SELECT " + COLUMNS + " FROM foster_order WHERE id = #{id} AND institution_id = #{institution}")
    FosterOrder findInstitution(long id, long institution);

    @Select("SELECT " + COLUMNS + " FROM foster_order WHERE id = #{id} AND institution_id = #{institution} FOR UPDATE")
    FosterOrder lockInstitution(long id, long institution);

    @Select("SELECT " + COLUMNS + " FROM foster_order WHERE customer_account_id = #{customer} AND create_request_id = #{requestId}")
    FosterOrder findByRequest(long customer, String requestId);

    @Select("<script>SELECT " + COLUMNS + " FROM foster_order WHERE customer_account_id = #{customer}"
            + "<if test='status != null'> AND status = #{status}</if> ORDER BY created_at DESC, id DESC</script>")
    IPage<FosterOrder> listCustomer(IPage<FosterOrder> page, long customer, OrderStatus status);

    @Select("<script>SELECT " + COLUMNS + " FROM foster_order WHERE institution_id = #{institution}"
            + "<if test='status != null'> AND status = #{status}</if> ORDER BY created_at DESC, id DESC</script>")
    IPage<FosterOrder> listInstitution(IPage<FosterOrder> page, long institution, OrderStatus status);

    @Select("<script>SELECT o.id AS order_id, p.name AS pet_name, i.name AS institution_name "
            + "FROM foster_order o LEFT JOIN pet p ON p.id = o.pet_id "
            + "LEFT JOIN institution i ON i.id = o.institution_id WHERE o.id IN "
            + "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach></script>")
    List<OrderNames> names(@Param("ids") List<Long> ids);

    @Select("SELECT " + COLUMNS + " FROM foster_order WHERE institution_id = #{institution}"
            + " AND customer_account_id = #{customer} ORDER BY created_at DESC, id DESC")
    IPage<FosterOrder> listInstitutionCustomer(IPage<FosterOrder> page, long institution, long customer);

    @Select("SELECT " + COLUMNS + """
            FROM foster_order WHERE institution_id = #{institution} AND (
                status = 'PENDING_CONFIRMATION'
                OR (status = 'CONFIRMED' AND check_in_date = #{today})
                OR (status = 'CHECKED_IN' AND check_out_date = #{today})
            ) ORDER BY check_in_date, id LIMIT 20
            """)
    List<FosterOrder> institutionTodos(long institution, LocalDate today);

    @Insert("""
            INSERT INTO foster_order (order_no, customer_account_id, institution_id, service_id, pet_id, create_request_id,
                check_in_date, check_out_date, stay_time_zone, nights, service_name_snapshot, nightly_price_snapshot,
                total_amount, cancellation_rule_snapshot)
            VALUES (#{orderNo}, #{customerAccountId}, #{institutionId}, #{serviceId}, #{petId}, #{createRequestId},
                #{checkInDate}, #{checkOutDate}, #{stayTimeZone}, #{nights}, #{serviceNameSnapshot}, #{nightlyPriceSnapshot},
                #{totalAmount}, CAST(#{cancellationRuleSnapshot} AS JSON))
            """)
    int insert(FosterOrder order);

    @Update("""
            UPDATE foster_order SET status = #{next},
                pay_deadline_at = COALESCE(#{deadline,jdbcType=TIMESTAMP}, pay_deadline_at),
                paid_at = COALESCE(#{paidAt,jdbcType=TIMESTAMP}, paid_at),
                checked_in_at = COALESCE(#{checkedIn,jdbcType=TIMESTAMP}, checked_in_at),
                checked_out_at = COALESCE(#{checkedOut,jdbcType=TIMESTAMP}, checked_out_at)
            WHERE id = #{id} AND status = #{expected}
            """)
    int transition(long id, OrderStatus expected, OrderStatus next, LocalDateTime deadline,
                   LocalDateTime paidAt, LocalDateTime checkedIn, LocalDateTime checkedOut);

    @Select("""
            SELECT id FROM foster_order WHERE status = 'AWAITING_PAYMENT' AND pay_deadline_at <= #{now}
            ORDER BY pay_deadline_at, id LIMIT #{limit}
            """)
    List<Long> expired(LocalDateTime now, int limit);
}
