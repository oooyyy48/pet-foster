package com.pawneighbors.foster.reporting.controller;

import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.common.web.ApiResponse;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.reporting.dto.ReportResponses.InstitutionOption;
import com.pawneighbors.foster.reporting.dto.ReportResponses.PlatformDashboard;
import com.pawneighbors.foster.reporting.dto.ReportResponses.PlatformSnapshot;
import com.pawneighbors.foster.reporting.dto.ReportResponses.Report;
import com.pawneighbors.foster.reporting.dto.ReportResponses.ReportEvent;
import com.pawneighbors.foster.reporting.model.ReportEventType;
import com.pawneighbors.foster.reporting.mapper.BookingReconciliationMapper.Discrepancies;
import com.pawneighbors.foster.reporting.service.BookingReconciliationService;
import com.pawneighbors.foster.reporting.service.ReportCsv;
import com.pawneighbors.foster.reporting.service.ReportingService;
import com.pawneighbors.foster.security.principal.CurrentActor;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/dashboard")
public class AdminDashboardController {
    private final ReportingService reports;
    private final BookingReconciliationService reconciliation;

    public AdminDashboardController(ReportingService reports, BookingReconciliationService reconciliation) {
        this.reports = reports;
        this.reconciliation = reconciliation;
    }

    @GetMapping("/reconciliation")
    public ApiResponse<Discrepancies> reconciliation(@AuthenticationPrincipal CurrentActor actor) {
        actor.requireRole(AccountRole.ADMIN);
        return ApiResponse.success(reconciliation.inspect());
    }

    @GetMapping
    public ApiResponse<PlatformDashboard> dashboard(@AuthenticationPrincipal CurrentActor actor,
            @RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to) {
        return ApiResponse.success(reports.platform(actor, from, to));
    }

    @GetMapping("/overview")
    public ApiResponse<PlatformSnapshot> overview(@AuthenticationPrincipal CurrentActor actor) {
        return ApiResponse.success(reports.platformSnapshot(actor));
    }

    @GetMapping("/report")
    public ApiResponse<Report> report(@AuthenticationPrincipal CurrentActor actor,
            @RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to,
            @RequestParam(required = false) Integer days, @RequestParam(required = false) @Positive Long institutionId,
            @RequestParam(defaultValue = "false") boolean compare) {
        return ApiResponse.success(reports.platformReport(actor, from, to, days, institutionId, compare));
    }

    @GetMapping("/report/institutions")
    public ApiResponse<List<InstitutionOption>> institutions(@AuthenticationPrincipal CurrentActor actor,
            @RequestParam(defaultValue = "") @Size(max = 120) String keyword) {
        return ApiResponse.success(reports.platformInstitutions(actor, keyword));
    }

    @GetMapping("/report/events")
    public ApiResponse<PageResult<ReportEvent>> events(@AuthenticationPrincipal CurrentActor actor,
            @RequestParam LocalDate date, @RequestParam ReportEventType metric,
            @RequestParam(required = false) @Positive Long institutionId,
            @RequestParam(defaultValue = "1") @Positive @Max(100000) long page,
            @RequestParam(defaultValue = "20") @Positive @Max(100) long pageSize) {
        return ApiResponse.success(reports.platformEvents(actor, date, metric, institutionId, page, pageSize));
    }

    @GetMapping("/report/export")
    public ResponseEntity<byte[]> export(@AuthenticationPrincipal CurrentActor actor,
            @RequestParam LocalDate from, @RequestParam LocalDate to,
            @RequestParam(required = false) @Positive Long institutionId,
            @RequestParam(defaultValue = "false") boolean compare,
            @RequestParam(required = false) LocalDate comparisonThrough) {
        var report = reports.platformExport(actor, from, to, institutionId, compare, comparisonThrough);
        var disposition = ContentDisposition.attachment().filename("dashboard-" + from + "-" + to + ".csv").build();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString()).body(ReportCsv.encodePlatform(report));
    }
}
