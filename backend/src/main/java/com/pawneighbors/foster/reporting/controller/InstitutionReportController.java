package com.pawneighbors.foster.reporting.controller;

import com.pawneighbors.foster.booking.dto.OrderResponses;
import com.pawneighbors.foster.common.web.ApiResponse;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.reporting.dto.ReportResponses;
import com.pawneighbors.foster.reporting.model.FulfillmentQueue;
import com.pawneighbors.foster.reporting.service.InstitutionFulfillmentService;
import com.pawneighbors.foster.reporting.service.ReportCsv;
import com.pawneighbors.foster.reporting.service.ReportingService;
import com.pawneighbors.foster.security.principal.CurrentActor;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/institution")
public class InstitutionReportController {
    private final ReportingService reports;
    private final InstitutionFulfillmentService fulfillment;

    public InstitutionReportController(ReportingService reports, InstitutionFulfillmentService fulfillment) {
        this.reports = reports;
        this.fulfillment = fulfillment;
    }

    @GetMapping("/dashboard")
    public ApiResponse<ReportResponses.InstitutionDashboard> dashboard(@AuthenticationPrincipal CurrentActor actor,
            @RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to) {
        return ApiResponse.success(reports.institutionDashboard(actor, from, to));
    }

    @GetMapping("/dashboard/fulfillment")
    public ApiResponse<ReportResponses.InstitutionFulfillment> fulfillment(@AuthenticationPrincipal CurrentActor actor,
            @RequestParam(defaultValue = "CHECK_IN") FulfillmentQueue queue,
            @RequestParam(defaultValue = "1") @Positive @Max(100000) long page) {
        return ApiResponse.success(fulfillment.read(actor, queue, page));
    }

    @GetMapping("/reports/orders")
    public ApiResponse<ReportResponses.Report> report(@AuthenticationPrincipal CurrentActor actor,
            @RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to) {
        return ApiResponse.success(reports.institutionReport(actor, from, to));
    }

    @GetMapping("/reports/orders/export")
    public ResponseEntity<byte[]> export(@AuthenticationPrincipal CurrentActor actor,
            @RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to) {
        var report = reports.institutionReport(actor, from, to);
        var disposition = ContentDisposition.attachment()
                .filename("orders-" + report.from() + "-" + report.to() + ".csv").build();
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString()).body(ReportCsv.encode(report));
    }

    @GetMapping("/customers")
    public ApiResponse<PageResult<ReportResponses.Customer>> customers(@AuthenticationPrincipal CurrentActor actor,
            @RequestParam(defaultValue = "1") @Positive @Max(100000) long page,
            @RequestParam(defaultValue = "20") @Positive @Max(100) long pageSize,
            @RequestParam(required = false) @Size(max = 80) String keyword,
            @RequestParam(defaultValue = "ALL") @Pattern(regexp = "ALL|FOLLOW_UP|ACTIVE|RETURNING") String segment) {
        return ApiResponse.success(reports.customers(actor, page, pageSize, keyword, segment));
    }

    @GetMapping("/customers/summary")
    public ApiResponse<ReportResponses.CustomerSummary> customerSummary(@AuthenticationPrincipal CurrentActor actor) {
        return ApiResponse.success(reports.customerSummary(actor));
    }

    @GetMapping("/customers/{id}")
    public ApiResponse<ReportResponses.Customer> customer(@AuthenticationPrincipal CurrentActor actor, @PathVariable @Positive long id) {
        return ApiResponse.success(reports.customer(actor, id));
    }

    @GetMapping("/customers/{id}/orders")
    public ApiResponse<PageResult<OrderResponses.Summary>> customerOrders(@AuthenticationPrincipal CurrentActor actor,
            @PathVariable @Positive long id, @RequestParam(defaultValue = "1") @Positive @Max(100000) long page,
            @RequestParam(defaultValue = "20") @Positive @Max(100) long pageSize) {
        return ApiResponse.success(reports.customerOrders(actor, id, page, pageSize));
    }
}
