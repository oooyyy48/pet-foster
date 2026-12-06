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
    record OrderNames(long orderId, String petName, String institutionName, String customerName,
                      LocalDateTime confirmationDeadlineAt, Long previousOrderId, Long petPhotoFileId) {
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

    @Select("""
            SELECT EXISTS (SELECT 1 FROM foster_order
                WHERE pet_id = #{petId} AND check_in_date < #{checkOut} AND check_out_date > #{checkIn}
                  AND status IN ('PENDING_CONFIRMATION', 'AWAITING_PAYMENT', 'CONFIRMED', 'CHECKED_IN', 'REFUND_PENDING'))
            """)
    boolean hasOverlappingStay(long petId, LocalDate checkIn, LocalDate checkOut);

    @Select("""
            SELECT EXISTS (SELECT 1 FROM foster_order o JOIN institution i ON i.id = o.institution_id
                WHERE i.owner_account_id = #{ownerId}
                  AND o.status IN ('CONFIRMED', 'CHECKED_IN', 'REFUND_PENDING'))
            """)
    boolean hasPaidOrdersRequiringCare(long ownerId);

    @Select("SELECT owner_account_id FROM institution WHERE id = #{institutionId}")
    Long institutionOwner(long institutionId);

    @Update("UPDATE foster_order SET confirmation_deadline_at = #{deadline} WHERE id = #{id}")
    int setConfirmationDeadline(long id, LocalDateTime deadline);

    @Update("UPDATE foster_order SET previous_order_id = #{previous} WHERE id = #{id}")
    int linkRenewal(long id, long previous);

    @Select("SELECT previous_order_id FROM foster_order WHERE id = #{id}")
    Long previousOrderId(long id);

    @Update("UPDATE foster_order SET care_snapshot = #{care} WHERE id = #{id}")
    int saveCareSnapshot(long id, String care);

    @Select("SELECT CAST(care_snapshot AS CHAR) FROM foster_order WHERE id = #{id}")
    String careSnapshot(long id);

    @Select("SELECT confirmation_deadline_at FROM foster_order WHERE id = #{id}")
    LocalDateTime confirmationDeadline(long id);

    @Select("""
            SELECT id FROM foster_order
            WHERE status = 'PENDING_CONFIRMATION' AND confirmation_deadline_at <= #{now}
            ORDER BY confirmation_deadline_at, id LIMIT 100
            """)
    List<Long> expiredConfirmations(LocalDateTime now);

    @Select("<script>SELECT " + COLUMNS + """
            FROM foster_order WHERE customer_account_id = #{customer}
            <if test="status != null">AND status = #{status}</if>
            <if test="keyword != null and !keyword.isBlank()">
                AND (LOCATE(#{keyword}, order_no) &gt; 0
                  OR EXISTS (SELECT 1 FROM pet p WHERE p.id = foster_order.pet_id AND LOCATE(#{keyword}, p.name) &gt; 0)
                  OR EXISTS (SELECT 1 FROM institution i WHERE i.id = foster_order.institution_id
                      AND LOCATE(#{keyword}, i.name) &gt; 0))
            </if>
            <choose>
              <when test="group == 'tasks'">AND status IN ('AWAITING_PAYMENT','PENDING_CONFIRMATION','REFUND_PENDING')</when>
              <when test="group == 'care'">AND status = 'CHECKED_IN'</when>
              <when test="group == 'upcoming'">AND status = 'CONFIRMED'</when>
              <when test="group == 'history'">AND status IN ('COMPLETED','CANCELLED','REJECTED','REFUNDED')</when>
            </choose>
            <choose>
              <when test="group == 'tasks' or group == 'all'">ORDER BY CASE status WHEN 'AWAITING_PAYMENT' THEN 0
                   WHEN 'PENDING_CONFIRMATION' THEN 1 WHEN 'REFUND_PENDING' THEN 2 WHEN 'CHECKED_IN' THEN 3
                   WHEN 'CONFIRMED' THEN 4 ELSE 5 END, created_at DESC, id DESC</when>
              <otherwise>ORDER BY created_at DESC, id DESC</otherwise>
            </choose>
            </script>
            """)
    IPage<FosterOrder> listCustomer(IPage<FosterOrder> page, long customer, OrderStatus status, String group, String keyword);

    @Select("<script>SELECT " + COLUMNS + """
            FROM foster_order WHERE institution_id = #{institution}
            <if test="status != null">AND status = #{status}</if>
            <if test="from != null">AND check_out_date &gt; #{from}</if>
            <if test="to != null">AND check_in_date &lt;= #{to}</if>
            <if test="keyword != null and !keyword.isBlank()">
                AND (LOCATE(#{keyword}, order_no) &gt; 0
                  OR EXISTS (SELECT 1 FROM pet p WHERE p.id = foster_order.pet_id AND LOCATE(#{keyword}, p.name) &gt; 0)
                  OR EXISTS (SELECT 1 FROM account a WHERE a.id = foster_order.customer_account_id
                    AND LOCATE(#{keyword}, a.nickname) &gt; 0))
            </if>
            <choose>
              <when test="sort == 'CHECK_IN'">ORDER BY check_in_date, id</when>
              <when test="sort == 'PRIORITY'">ORDER BY CASE status WHEN 'PENDING_CONFIRMATION' THEN 0
                 WHEN 'CHECKED_IN' THEN 1 WHEN 'CONFIRMED' THEN 2 WHEN 'AWAITING_PAYMENT' THEN 3 ELSE 4 END,
                 CASE WHEN status = 'PENDING_CONFIRMATION' THEN confirmation_deadline_at END,
                 check_in_date, id</when>
              <otherwise>ORDER BY created_at DESC, id DESC</otherwise>
            </choose>
            </script>
            """)
    IPage<FosterOrder> listInstitution(IPage<FosterOrder> page, long institution, OrderStatus status,
                                      String keyword, LocalDate from, LocalDate to, String sort);

    @Select("<script>SELECT o.id AS order_id, p.name AS pet_name, i.name AS institution_name, "
            + "a.nickname AS customer_name, o.confirmation_deadline_at, o.previous_order_id, p.photo_file_id AS pet_photo_file_id "
            + "FROM foster_order o LEFT JOIN pet p ON p.id = o.pet_id "
            + "LEFT JOIN institution i ON i.id = o.institution_id JOIN account a ON a.id = o.customer_account_id WHERE o.id IN "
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
