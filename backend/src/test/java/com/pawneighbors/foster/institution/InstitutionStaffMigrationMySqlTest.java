package com.pawneighbors.foster.institution;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

@EnabledIfEnvironmentVariable(named = "FOSTER_TEST_UPGRADE_DB_URL", matches = "jdbc:mysql:.+")
class InstitutionStaffMigrationMySqlTest {
    @Test
    void upgradesVersionElevenWithExistingInstitutionOrdersAndAccounting() {
        var source = new DriverManagerDataSource(System.getenv("FOSTER_TEST_UPGRADE_DB_URL"),
                System.getenv().getOrDefault("FOSTER_TEST_DB_USER", "root"),
                System.getenv().getOrDefault("FOSTER_TEST_DB_PASSWORD", ""));
        var db = new JdbcTemplate(source);
        Flyway.configure().dataSource(source).target("11").load().migrate();
        assertThat(db.queryForObject("SELECT MAX(CAST(version AS UNSIGNED)) FROM flyway_schema_history", Integer.class))
                .as("Use a fresh, dedicated upgrade-test schema").isEqualTo(11);
        db.update("""
                INSERT INTO account (id, phone, password_hash, role, credential_version) VALUES
                (101, '19900000301', 'migration-only', 'INSTITUTION', 3),
                (102, '19900000302', 'migration-only', 'CUSTOMER', 0)
                """);
        db.update("""
                INSERT INTO institution (id, owner_account_id, name, description, city_code, address, longitude, latitude,
                    time_zone, contact_name, contact_phone, opening_hours, status)
                VALUES (201, 101, '旧机构', '升级测试', '310100', '测试地址', 121, 31, 'Asia/Shanghai', '测试',
                    '19900000301', JSON_OBJECT(), 'APPROVED')
                """);
        db.update("""
                INSERT INTO service_package (id, institution_id, name, pet_species, nightly_price, default_capacity, description)
                VALUES (301, 201, '旧套餐', 'CAT', 100, 2, '升级测试')
                """);
        db.update("INSERT INTO pet (id, owner_account_id, name, species) VALUES (401, 102, '测试宠物', 'CAT')");
        db.update("""
                INSERT INTO foster_order (id, order_no, customer_account_id, institution_id, service_id, pet_id,
                    create_request_id, check_in_date, check_out_date, stay_time_zone, nights, service_name_snapshot,
                    nightly_price_snapshot, total_amount, cancellation_rule_snapshot, status, pay_deadline_at, paid_at,
                    checked_in_at, checked_out_at)
                VALUES (501, 'V11-ORDER-501', 102, 201, 301, 401, 'v11-seed-order', '2025-01-01', '2025-01-02',
                    'Asia/Shanghai', 1, '旧套餐', 100, 100, JSON_OBJECT(), 'COMPLETED', '2025-01-01 12:00:00',
                    '2025-01-01 10:00:00', '2025-01-01 13:00:00', '2025-01-02 13:00:00')
                """);
        db.update("""
                INSERT INTO order_status_history (order_id, from_status, to_status, actor_type, actor_account_id, reason_code)
                VALUES (501, 'CHECKED_IN', 'COMPLETED', 'INSTITUTION', 101, 'CHECKED_OUT')
                """);
        db.update("INSERT INTO institution_wallet (institution_id, available_balance) VALUES (201, 92)");
        db.update("""
                INSERT INTO order_settlement (order_id, institution_id, rule_version, paid_amount, refunded_amount,
                    commission_amount, institution_amount) VALUES (501, 201, 1, 100, 0, 8, 92)
                """);

        var before = snapshot(db);
        Flyway.configure().dataSource(source).target("13").load().migrate();
        db.update("""
                INSERT INTO order_message(id,order_id,sender_id,client_message_id,content)
                VALUES (701,501,102,'m1','未读'),(702,501,102,'m2','已读'),(703,501,102,'m3','待发送')
                """);
        db.update("""
                INSERT INTO notification_outbox(id,event_key,account_id,category,title,content,resource_type,resource_id,status,delivered_at)
                VALUES (801,'order:message:701',101,'ORDER_MESSAGE','t','c','ORDER',501,'DELIVERED',CURRENT_TIMESTAMP(3)),
                       (802,'order:message:702',101,'ORDER_MESSAGE','t','c','ORDER',501,'DELIVERED',CURRENT_TIMESTAMP(3)),
                       (803,'order:message:703',101,'ORDER_MESSAGE','t','c','ORDER',501,'PENDING',NULL)
                """);
        db.update("""
                INSERT INTO notification(account_id,outbox_id,category,title,content,resource_type,resource_id,read_at)
                VALUES (101,801,'ORDER_MESSAGE','t','c','ORDER',501,NULL),
                       (101,802,'ORDER_MESSAGE','t','c','ORDER',501,CURRENT_TIMESTAMP(3))
                """);
        Flyway.configure().dataSource(source).load().migrate();
        assertThat(db.queryForList("SELECT id FROM order_message WHERE read_at IS NULL ORDER BY id",Long.class))
                .containsExactly(701L,703L);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM chat_channel",Integer.class)).isEqualTo(2);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM notification_outbox WHERE status='PENDING'",Integer.class)).isZero();
        assertThat(snapshot(db)).isEqualTo(before);
        assertThat(db.queryForObject("SELECT credential_version FROM account WHERE id=101 AND staff_institution_id IS NULL",
                Long.class)).isEqualTo(3L);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM institution_staff_audit", Integer.class)).isZero();
    }

    private static List<Object> snapshot(JdbcTemplate db) {
        return List.of(
                db.queryForObject("SELECT owner_account_id FROM institution WHERE id=201", Long.class),
                db.queryForObject("SELECT institution_id FROM foster_order WHERE id=501", Long.class),
                db.queryForObject("SELECT actor_account_id FROM order_status_history WHERE order_id=501", Long.class),
                db.queryForObject("SELECT institution_amount FROM order_settlement WHERE order_id=501", BigDecimal.class),
                db.queryForObject("SELECT available_balance FROM institution_wallet WHERE institution_id=201", BigDecimal.class));
    }
}
