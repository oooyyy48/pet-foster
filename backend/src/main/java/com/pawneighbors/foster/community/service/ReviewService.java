package com.pawneighbors.foster.community.service;

import static com.pawneighbors.foster.booking.service.OrderQueryService.requireOrder;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.booking.mapper.OrderMapper;
import com.pawneighbors.foster.booking.model.OrderStatus;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.common.mapper.GeneratedIdMapper;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.community.dto.CustomerReviewPage;
import com.pawneighbors.foster.community.dto.ReviewRequests;
import com.pawneighbors.foster.community.dto.ReviewSummary;
import com.pawneighbors.foster.community.dto.ReviewResponse;
import com.pawneighbors.foster.community.mapper.ReviewMapper;
import com.pawneighbors.foster.community.mapper.ReviewReportMapper;
import com.pawneighbors.foster.community.model.ReviewStatus;
import com.pawneighbors.foster.institution.mapper.InstitutionMapper;
import com.pawneighbors.foster.institution.service.InstitutionAccess;
import com.pawneighbors.foster.institution.service.InstitutionSearchService;
import com.pawneighbors.foster.notification.service.NotificationOutboxService;
import com.pawneighbors.foster.security.principal.CurrentActor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReviewService {
    private final OrderMapper orders;
    private final ReviewMapper reviews;
    private final ReviewReportMapper reports;
    private final InstitutionMapper institutions;
    private final InstitutionAccess access;
    private final InstitutionSearchService catalog;
    private final GeneratedIdMapper ids;
    private final NotificationOutboxService outbox;

    public ReviewService(OrderMapper orders, ReviewMapper reviews, ReviewReportMapper reports,
                         InstitutionMapper institutions, InstitutionAccess access, InstitutionSearchService catalog,
                         GeneratedIdMapper ids, NotificationOutboxService outbox) {
        this.orders = orders;
        this.reviews = reviews;
        this.reports = reports;
        this.institutions = institutions;
        this.access = access;
        this.catalog = catalog;
        this.ids = ids;
        this.outbox = outbox;
    }

    @Transactional
    public ReviewResponse create(CurrentActor actor, long orderId, ReviewRequests.Create request) {
        actor.requireRole(AccountRole.CUSTOMER);
        var order = requireOrder(orders.lockCustomer(orderId, actor.id()));
        if (order.status() != OrderStatus.COMPLETED || reviews.findOrder(orderId) != null) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT);
        }
        reviews.insert(orderId, request.stars(), request.content().strip());
        long review = ids.lastInsertId();
        institutions.addRating(order.institutionId(), request.stars());
        outbox.reviewReceived(review, access.ownerAccountId(order.institutionId()));
        return reviews.find(review).toResponse(true);
    }

    @Transactional(readOnly = true)
    public CustomerReviewPage listCustomer(CurrentActor actor, CustomerReviewPage.Filter filter, long page, long size) {
        actor.requireRole(AccountRole.CUSTOMER);
        var counts = reviews.customerCounts(actor.id());
        var rows = reviews.listCustomer(new Page<>(page, size, false), actor.id(), filter.name());
        return new CustomerReviewPage(rows.getRecords().stream().map(ReviewMapper.CustomerRow::toStay).toList(),
                counts.totalFor(filter), page, size, counts);
    }

    @Transactional(readOnly = true)
    public ReviewResponse customerReview(CurrentActor actor, long orderId) {
        actor.requireRole(AccountRole.CUSTOMER);
        requireOrder(orders.findCustomer(orderId, actor.id()));
        var review = reviews.findOrder(orderId);
        if (review == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        return review.toResponse(true);
    }

    @Transactional
    public ReviewResponse reply(CurrentActor actor, long id, ReviewRequests.Reply request) {
        var review = reviews.findInstitution(id, access.getOwned(actor).id());
        if (review == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        if (reviews.reply(id, actor.id(), request.content().strip()) != 1) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT);
        }
        outbox.reviewReplied(id, review.customerId(), review.orderId());
        return reviews.find(id).toResponse(true);
    }

    @Transactional
    public ReviewResponse report(CurrentActor actor, long id, ReviewRequests.Report request) {
        var institution = access.getOwned(actor);
        var review = reviews.findInstitution(id, institution.id());
        if (review == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        if (review.status() != ReviewStatus.VISIBLE) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT);
        }
        if (reports.findPendingId(id, actor.id()) != null) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT);
        }
        try {
            reports.insert(id, actor.id(), request.reason().strip());
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT);
        }
        long report = ids.lastInsertId();
        outbox.reviewReported(report, id);
        return reviews.find(id).toResponse(true);
    }

    @Transactional(readOnly = true)
    public PageResult<ReviewResponse> listPublic(long institution, long page, long size) {
        catalog.requirePublicInstitution(institution);
        var result = reviews.listPublic(new Page<>(page, size), institution);
        return new PageResult<>(result.getRecords().stream().map(row -> row.toResponse(false)).toList(),
                result.getTotal(), page, size);
    }

    @Transactional(readOnly = true)
    public ReviewSummary summary(CurrentActor actor) {
        return reviews.summary(access.getOwned(actor).id());
    }

    @Transactional(readOnly = true)
    public PageResult<ReviewResponse> listOwned(CurrentActor actor, Boolean replied, Integer stars, long page, long size) {
        var result = reviews.listOwned(new Page<>(page, size), access.getOwned(actor).id(), replied, stars);
        return new PageResult<>(result.getRecords().stream().map(row -> row.toResponse(true)).toList(),
                result.getTotal(), page, size);
    }
}
