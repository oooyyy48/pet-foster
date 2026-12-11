package com.pawneighbors.foster.reporting.service;

import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.institution.model.InstitutionStatus;
import com.pawneighbors.foster.institution.service.InstitutionAccess;
import com.pawneighbors.foster.reporting.dto.ReportResponses.FulfillmentItem;
import com.pawneighbors.foster.reporting.dto.ReportResponses.InstitutionFulfillment;
import com.pawneighbors.foster.reporting.mapper.InstitutionFulfillmentMapper;
import com.pawneighbors.foster.reporting.model.FulfillmentQueue;
import com.pawneighbors.foster.security.principal.CurrentActor;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InstitutionFulfillmentService {
    private static final int PAGE_SIZE = 10;

    private final InstitutionAccess institutions;
    private final InstitutionFulfillmentMapper tasks;
    private final Clock clock;

    public InstitutionFulfillmentService(InstitutionAccess institutions, InstitutionFulfillmentMapper tasks, Clock clock) {
        this.institutions = institutions;
        this.tasks = tasks;
        this.clock = clock;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public InstitutionFulfillment read(CurrentActor actor, FulfillmentQueue queue, long page) {
        var institution = institutions.memberInstitution(actor);
        if (institution.status() != InstitutionStatus.APPROVED) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        var instant = clock.instant();
        var today = instant.atZone(ZoneId.of(institution.timeZone())).toLocalDate();
        var now = LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
        var counts = tasks.counts(institution.id(), today, now);
        long total = switch (queue) {
            case ACCEPT -> counts.awaitingConfirmation();
            case CHECK_IN -> counts.checkIns();
            case DAILY_RECORD -> counts.dailyRecords();
            case CHECK_OUT -> counts.checkOuts();
        };
        long offset = (page - 1) * PAGE_SIZE;
        List<FulfillmentItem> items = total <= offset ? List.of()
                : tasks.queue(institution.id(), today, now, queue, PAGE_SIZE, offset).stream()
                .map(row -> new FulfillmentItem(Long.toString(row.id()), row.orderNo(), row.petName(), row.serviceName(),
                        row.checkIn(), row.checkOut(), row.confirmationDeadlineAt() == null ? null
                                : row.confirmationDeadlineAt().toInstant(ZoneOffset.UTC)))
                .toList();
        return new InstitutionFulfillment(today, institution.timeZone(), instant, counts, queue,
                new PageResult<>(items, total, page, PAGE_SIZE));
    }
}
