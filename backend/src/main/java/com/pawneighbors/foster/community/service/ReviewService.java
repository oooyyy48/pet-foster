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
import com.pawneighbors.foster.community.dto.ReviewRequests;
import com.pawneighbors.foster.community.dto.ReviewResponse;
import com.pawneighbors.foster.community.mapper.ReviewMapper;
import com.pawneighbors.foster.institution.mapper.InstitutionMapper;
import com.pawneighbors.foster.institution.service.InstitutionAccess;
import com.pawneighbors.foster.institution.service.InstitutionSearchService;
import com.pawneighbors.foster.security.principal.CurrentActor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReviewService {
    private final OrderMapper orders;
    private final ReviewMapper reviews;
    private final InstitutionMapper institutions;
    private final InstitutionAccess access;
    private final InstitutionSearchService catalog;
    private final GeneratedIdMapper ids;

    public ReviewService(OrderMapper orders, ReviewMapper reviews, InstitutionMapper institutions,
                         InstitutionAccess access, InstitutionSearchService catalog, GeneratedIdMapper ids) {
        this.orders = orders;
        this.reviews = reviews;
        this.institutions = institutions;
        this.access = access;
        this.catalog = catalog;
        this.ids = ids;
    }

    @Transactional
    public ReviewResponse create(CurrentActor actor, long orderId, ReviewRequests.Create request) {
        actor.requireRole(AccountRole.CUSTOMER);
        var order = requireOrder(orders.lockCustomer(orderId, actor.id()));
        if (order.status() != OrderStatus.COMPLETED || reviews.findOrder(orderId) != null) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT);
        }
        reviews.insert(orderId, request.stars(), request.content());
        long review = ids.lastInsertId();
        institutions.addRating(order.institutionId(), request.stars());
        return reviews.find(review).toResponse(true);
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
        if (reviews.reply(id, actor.id(), request.content()) != 1) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT);
        }
        return reviews.find(id).toResponse(true);
    }

    @Transactional(readOnly = true)
    public PageResult<ReviewResponse> listPublic(long institution, long page, long size) {
        catalog.requirePublicInstitution(institution);
        return list(institution, page, size, false);
    }

    @Transactional(readOnly = true)
    public PageResult<ReviewResponse> listOwned(CurrentActor actor, long page, long size) {
        return list(access.getOwned(actor).id(), page, size, true);
    }

    private PageResult<ReviewResponse> list(long institution, long page, long size, boolean showOrder) {
        var result = reviews.list(new Page<>(page, size), institution);
        return new PageResult<>(result.getRecords().stream().map(row -> row.toResponse(showOrder)).toList(),
                result.getTotal(), page, size);
    }
}
