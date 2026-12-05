package com.pawneighbors.foster.reporting.service;

import com.pawneighbors.foster.reporting.dto.ReportResponses.Report;
import com.pawneighbors.foster.reporting.dto.ReportResponses.Day;
import com.pawneighbors.foster.reporting.dto.ReportResponses.Metrics;
import java.nio.charset.StandardCharsets;

public final class ReportCsv {
    private ReportCsv() {
    }

    public static byte[] encode(Report report) {
        var csv = new StringBuilder("\uFEFFdate,timeZone,currency,accountingBasis,createdOrders,completedOrders,payments,"
                + "refunds,paidAmount,refundedAmount,netAmount,topupAmount\r\n");
        for (var day : report.days()) {
            csv.append(cell(day.date().toString())).append(',').append(cell(report.timeZone())).append(',')
                    .append(cell(report.currency())).append(',').append(cell(report.accountingBasis())).append(',');
            appendMetrics(csv, day.metrics(), true);
        }
        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    public static byte[] encodePlatform(Report report) {
        var csv = new StringBuilder("\uFEFFperiod,comparable,date,timeZone,generatedAt,institutionId,institutionName,currency,"
                + "accountingBasis,createdOrders,completedOrders,payments,refunds,paidAmount,refundedAmount,netAmount,topupAmount\r\n");
        for (var day : report.days()) appendPlatformDay(csv, report, day, false);
        if (report.comparison() != null) {
            for (var day : report.comparison().previousDays()) appendPlatformDay(csv, report, day, true);
        }
        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static void appendPlatformDay(StringBuilder csv, Report report, Day day, boolean previous) {
        var scope = report.institution();
        var comparison = report.comparison();
        var comparable = comparison == null ? "" : Boolean.toString(previous || !day.date().isAfter(comparison.currentTo()));
        csv.append(previous ? "PREVIOUS" : "CURRENT").append(',').append(comparable).append(',')
                .append(cell(day.date().toString())).append(',').append(cell(report.timeZone())).append(',')
                .append(cell(report.generatedAt().toString())).append(',')
                .append(scope == null ? "" : cell(scope.id())).append(',')
                .append(scope == null ? "" : cell(scope.name())).append(',')
                .append(cell(report.currency())).append(',').append(cell(report.accountingBasis())).append(',');
        appendMetrics(csv, day.metrics(), scope == null);
    }

    private static void appendMetrics(StringBuilder csv, Metrics metrics, boolean includeTopups) {
        csv.append(metrics.createdOrders()).append(',').append(metrics.completedOrders()).append(',')
                .append(metrics.payments()).append(',').append(metrics.refunds()).append(',')
                .append(metrics.paidAmount()).append(',').append(metrics.refundedAmount()).append(',')
                .append(metrics.netAmount()).append(',').append(includeTopups ? metrics.topupAmount() : "").append("\r\n");
    }

    static String cell(String value) {
        String trimmed = value.stripLeading();
        if (value.startsWith("\t") || value.startsWith("\r") || value.startsWith("\n")
                || (!trimmed.isEmpty() && "=+-@＝＋－＠".indexOf(trimmed.charAt(0)) >= 0)) {
            value = "'" + value;
        }
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }
}
