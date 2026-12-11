package com.pawneighbors.foster.reporting.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.admin.service.SiteOwnerService;
import com.pawneighbors.foster.booking.dto.OrderResponses;
import com.pawneighbors.foster.booking.entity.FosterOrder;
import com.pawneighbors.foster.booking.mapper.OrderMapper;
import com.pawneighbors.foster.booking.mapper.AdminOrderQueryMapper;
import com.pawneighbors.foster.booking.model.OrderException;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.institution.service.InstitutionAccess;
import com.pawneighbors.foster.reporting.dto.ReportResponses;
import com.pawneighbors.foster.reporting.mapper.InstitutionCustomerMapper;
import com.pawneighbors.foster.reporting.mapper.ReportMapper;
import com.pawneighbors.foster.reporting.mapper.ReportMapper.DayRow;
import com.pawneighbors.foster.reporting.model.ReportPeriod;
import com.pawneighbors.foster.reporting.model.ReportEventType;
import com.pawneighbors.foster.security.principal.CurrentActor;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ReportingService {
    private final InstitutionAccess institutions;
    private final InstitutionCustomerMapper customers;
    private final OrderMapper orders;
    private final AdminOrderQueryMapper adminOrders;
    private final ReportMapper reports;
    private final SiteOwnerService owners;
    private final Clock clock;
    private final ZoneId platformZone;

    public ReportingService(InstitutionAccess institutions, InstitutionCustomerMapper customers, OrderMapper orders,
                            AdminOrderQueryMapper adminOrders, ReportMapper reports, SiteOwnerService owners, Clock clock,
                            @Value("${foster.platform-time-zone}") String platformZone) {
        this.institutions = institutions;
        this.customers = customers;
        this.orders = orders;
        this.adminOrders = adminOrders;
        this.reports = reports;
        this.owners = owners;
        this.clock = clock;
        this.platformZone = ZoneId.of(platformZone);
    }

    public ReportResponses.PlatformDashboard platform(CurrentActor actor, LocalDate from, LocalDate to) {
        actor.requireRole(AccountRole.ADMIN);
        var now = clock.instant();
        return new ReportResponses.PlatformDashboard(reports.overview(),
                report(null, ReportPeriod.resolve(from, to, platformZone, now), now));
    }

    public ReportResponses.PlatformSnapshot platformSnapshot(CurrentActor actor) {
        actor.requireRole(AccountRole.ADMIN);
        var now = clock.instant();
        var overview = reports.overview();
        var todos = new ReportResponses.PlatformTodos(
                todoItems(reports.oldestInstitutionReviews(), now),
                todoItems(reports.oldestRefunds(), now),
                todoItems(reports.oldestComplaints(), now));
        var counts = adminOrders.countExceptions(LocalDateTime.ofInstant(now, ZoneOffset.UTC), adminOrders.zoneDates(now));
        return new ReportResponses.PlatformSnapshot(overview, now, platformZone.getId(), todos, Map.of(
                OrderException.PAYMENT_OVERDUE, counts.paymentOverdue(),
                OrderException.CHECK_IN_OVERDUE, counts.checkInOverdue(),
                OrderException.CHECK_OUT_OVERDUE, counts.checkOutOverdue()));
    }

    private List<ReportResponses.TodoItem> todoItems(List<ReportMapper.TodoRow> rows, Instant now) {
        return rows.stream().map(row -> {
            var queuedAt = row.queuedAt().toInstant(ZoneOffset.UTC);
            return new ReportResponses.TodoItem(Long.toString(row.id()), row.label(), row.status(), queuedAt,
                    Math.max(0, Duration.between(queuedAt, now).getSeconds()));
        }).toList();
    }

    public ReportResponses.Report platformReport(CurrentActor actor, LocalDate from, LocalDate to, Integer days,
                                                   Long institutionId, boolean compare) {
        actor.requireRole(AccountRole.ADMIN);
        return platformReport(from, to, days, institutionId, compare, null);
    }

    private ReportResponses.Report platformReport(LocalDate from, LocalDate to, Integer days, Long institutionId,
                                                    boolean compare, LocalDate comparisonThrough) {
        var now = clock.instant();
        var today = now.atZone(platformZone).toLocalDate();
        if (days != null) {
            if (from != null || to != null || (days != 7 && days != 30)) {
                throw new BusinessException(ErrorCode.INVALID_REQUEST);
            }
            to = today;
            from = to.minusDays(days - 1L);
        }
        var period = ReportPeriod.resolve(from, to, platformZone, now);
        if (comparisonThrough != null && (!compare || comparisonThrough.isBefore(period.from())
                || comparisonThrough.isAfter(period.to()) || !comparisonThrough.isBefore(today))) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        var scope = institutionOption(institutionId);
        var current = reports.daily(institutionId, period.windows());
        ReportResponses.Comparison comparison = null;
        if (compare) {
            var completeTo = comparisonThrough != null ? comparisonThrough : period.to().isBefore(today) ? period.to() : today.minusDays(1);
            if (!completeTo.isBefore(period.from())) {
                long length = ChronoUnit.DAYS.between(period.from(), completeTo) + 1;
                var previousFrom = period.from().minusDays(length);
                var previousTo = period.from().minusDays(1);
                if (previousFrom.getYear() >= 1000) {
                    var previous = reports.daily(institutionId, new ReportPeriod(previousFrom, previousTo, platformZone).windows());
                    var complete = current.stream().filter(row -> !row.date().isAfter(completeTo)).toList();
                    comparison = new ReportResponses.Comparison(period.from(), completeTo, previousFrom, previousTo,
                            totals(complete), totals(previous), dailyResponses(previous));
                }
            }
        }
        return new ReportResponses.Report(period.from(), period.to(), platformZone.getId(), now, "CNY", "SIMULATED_WALLET",
                totals(current), dailyResponses(current), scope, comparison);
    }

    public ReportResponses.Report platformExport(CurrentActor actor, LocalDate from, LocalDate to, Long institutionId,
                                                  boolean compare, LocalDate comparisonThrough) {
        owners.require(actor);
        return platformReport(from, to, null, institutionId, compare, comparisonThrough);
    }

    public List<ReportResponses.InstitutionOption> platformInstitutions(CurrentActor actor, String keyword) {
        actor.requireRole(AccountRole.ADMIN);
        return reports.institutionOptions(keyword.strip()).stream().map(this::institutionOption).toList();
    }

    public PageResult<ReportResponses.ReportEvent> platformEvents(CurrentActor actor, LocalDate date, ReportEventType metric,
                                                                   Long institutionId, long page, long size) {
        actor.requireRole(AccountRole.ADMIN);
        institutionOption(institutionId);
        var period = ReportPeriod.resolve(date, date, platformZone, clock.instant());
        var result = reports.events(new Page<>(page, size), institutionId, period.window(date), metric);
        var items = result.getRecords().stream().map(row -> new ReportResponses.ReportEvent(
                Long.toString(row.id()), Long.toString(row.orderId()), row.orderNo(), row.serviceName(),
                row.occurredAt().toInstant(ZoneOffset.UTC), row.amount() == null ? null : amount(row.amount()))).toList();
        return new PageResult<>(items, result.getTotal(), page, size);
    }

    private ReportResponses.InstitutionOption institutionOption(Long id) {
        if (id == null) return null;
        var row = reports.institution(id);
        if (row == null) throw new BusinessException(ErrorCode.NOT_FOUND);
        return institutionOption(row);
    }

    private ReportResponses.InstitutionOption institutionOption(ReportMapper.InstitutionRow row) {
        return new ReportResponses.InstitutionOption(Long.toString(row.id()), row.name());
    }

    public ReportResponses.InstitutionDashboard institutionDashboard(CurrentActor actor, LocalDate from, LocalDate to) {
        var institution = institutions.getOwned(actor);
        var now = clock.instant();
        var zone = ZoneId.of(institution.timeZone());
        var today = now.atZone(zone).toLocalDate();
        var next = orders.institutionTodos(institution.id(), today).stream().map(OrderResponses.Summary::from).toList();
        return new ReportResponses.InstitutionDashboard(today, reports.workload(institution.id(), today), next,
                report(institution.id(), ReportPeriod.resolve(from, to, zone, now), now));
    }

    public ReportResponses.Report institutionReport(CurrentActor actor, LocalDate from, LocalDate to) {
        var institution = institutions.getOwned(actor);
        var now = clock.instant();
        return report(institution.id(), ReportPeriod.resolve(from, to, ZoneId.of(institution.timeZone()), now), now);
    }

    public PageResult<ReportResponses.Customer> customers(CurrentActor actor, long page, long size, String keyword,
                                                          String segment) {
        long institution = institutions.getOwned(actor).id();
        String term = keyword == null || keyword.isBlank() ? null : keyword.strip();
        var result = customers.list(new Page<>(page, size), institution, term, segment);
        var pets = petsByCustomer(institution, result.getRecords().stream().map(InstitutionCustomerMapper.Row::id).toList());
        return new PageResult<>(result.getRecords().stream()
                .map(row -> row.response(pets.getOrDefault(row.id(), List.of()))).toList(),
                result.getTotal(), page, size);
    }

    public ReportResponses.CustomerSummary customerSummary(CurrentActor actor) {
        return customers.summary(institutions.getOwned(actor).id());
    }

    public ReportResponses.Customer customer(CurrentActor actor, long id) {
        long institution = institutions.getOwned(actor).id();
        return requireCustomer(institution, id).response(petsByCustomer(institution, List.of(id)).getOrDefault(id, List.of()));
    }

    public PageResult<OrderResponses.Summary> customerOrders(CurrentActor actor, long id, long page, long size) {
        long institution = institutions.getOwned(actor).id();
        requireCustomer(institution, id);
        var result = orders.listInstitutionCustomer(new Page<>(page, size), institution, id);
        var records = result.getRecords();
        var names = records.isEmpty() ? Map.<Long, OrderMapper.OrderNames>of()
                : orders.names(records.stream().map(FosterOrder::id).toList()).stream()
                        .collect(Collectors.toMap(OrderMapper.OrderNames::orderId, Function.identity()));
        return new PageResult<>(records.stream().map(order -> {
            var name = names.get(order.id());
            return name == null ? OrderResponses.Summary.from(order)
                    : OrderResponses.Summary.from(order, name.petName(), name.institutionName(), name.customerName(),
                            name.confirmationDeadlineAt(), name.previousOrderId(), null);
        }).toList(), result.getTotal(), page, size);
    }

    private Map<Long, List<String>> petsByCustomer(long institution, List<Long> ids) {
        if (ids.isEmpty()) return Map.of();
        return customers.pets(institution, ids).stream().collect(Collectors.groupingBy(
                InstitutionCustomerMapper.PetRow::customerId, LinkedHashMap::new,
                Collectors.mapping(InstitutionCustomerMapper.PetRow::petName, Collectors.toList())));
    }

    private InstitutionCustomerMapper.Row requireCustomer(long institution, long id) {
        var row = customers.find(institution, id);
        if (row == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        return row;
    }

    private ReportResponses.Report report(Long institution, ReportPeriod period, Instant now) {
        var rows = reports.daily(institution, period.windows());
        return new ReportResponses.Report(period.from(), period.to(), period.zone().getId(), now, "CNY",
                "SIMULATED_WALLET", totals(rows), dailyResponses(rows));
    }

    private ReportResponses.Metrics totals(List<DayRow> rows) {
        var totals = rows.stream().reduce(new DayRow(null, 0, 0, 0, 0,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO), DayRow::plus);
        return metrics(totals);
    }

    private List<ReportResponses.Day> dailyResponses(List<DayRow> rows) {
        return rows.stream().map(row -> new ReportResponses.Day(row.date(), metrics(row))).toList();
    }

    private ReportResponses.Metrics metrics(DayRow row) {
        return new ReportResponses.Metrics(row.createdOrders(), row.completedOrders(), row.payments(), row.refunds(),
                amount(row.paidAmount()), amount(row.refundedAmount()),
                amount(row.paidAmount().subtract(row.refundedAmount())), amount(row.topupAmount()));
    }

    private String amount(BigDecimal value) {
        return value.setScale(2).toPlainString();
    }
}
