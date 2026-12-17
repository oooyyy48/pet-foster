package com.pawneighbors.foster.institution.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.common.mapper.GeneratedIdMapper;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.institution.dto.request.ServicePackageRequest;
import com.pawneighbors.foster.institution.dto.response.ServicePackageResponse;
import com.pawneighbors.foster.institution.entity.InstitutionEntity;
import com.pawneighbors.foster.institution.entity.ServicePackageEntity;
import com.pawneighbors.foster.institution.mapper.ServicePackageMapper;
import com.pawneighbors.foster.institution.model.InstitutionStatus;
import com.pawneighbors.foster.institution.model.ServiceStatus;
import com.pawneighbors.foster.security.principal.CurrentActor;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
public class ServicePackageService {
    private static final int ACTIVATION_WINDOW_DAYS = 30;

    private final InstitutionAccess access;
    private final ServicePackageMapper packages;
    private final ServicePackageMediaService packageMedia;
    private final GeneratedIdMapper ids;
    private final ObjectMapper json;
    private final Clock clock;

    public ServicePackageService(InstitutionAccess access, ServicePackageMapper packages,
                                 ServicePackageMediaService packageMedia, GeneratedIdMapper ids,
                                 ObjectMapper json, Clock clock) {
        this.access = access;
        this.packages = packages;
        this.packageMedia = packageMedia;
        this.ids = ids;
        this.json = json;
        this.clock = clock;
    }

    public PageResult<ServicePackageResponse> list(CurrentActor actor, long page, long size, boolean archived) {
        var institution = access.getOwned(actor);
        var result = archived
                ? packages.listArchived(new Page<>(page, size), institution.id())
                : packages.list(new Page<>(page, size), institution.id());
        var coverage = archived ? Map.<Long, Integer>of() : coverage(result.getRecords(), institution);
        var images = packageMedia.imagesByService(result.getRecords().stream().map(ServicePackageEntity::id).toList());
        var items = result.getRecords().stream()
                .map(item -> response(item, archived ? null : coverage.getOrDefault(item.id(), 0),
                        images.getOrDefault(item.id(), ServicePackageMediaService.Images.EMPTY)))
                .toList();
        return new PageResult<>(items, result.getTotal(), page, size);
    }

    public ServicePackageResponse get(CurrentActor actor, long id) {
        return response(requirePresent(packages.findOwned(access.getOwned(actor).id(), id)));
    }

    @Transactional
    public ServicePackageResponse create(CurrentActor actor, ServicePackageRequest request) {
        var institution = access.lockOwned(actor);
        packages.insert(institution.id(), request, cancellationRule(request.cancellationRuleOverride()));
        long id = ids.lastInsertId();
        packageMedia.replace(actor, id, request.environmentFileIds(), request.foodFileIds());
        return response(packages.findOwned(institution.id(), id));
    }

    @Transactional
    public ServicePackageResponse update(CurrentActor actor, long id, ServicePackageRequest request) {
        var institution = access.lockOwned(actor);
        requirePresent(packages.lockOwned(institution.id(), id));
        packages.update(id, request, cancellationRule(request.cancellationRuleOverride()));
        packageMedia.replace(actor, id, request.environmentFileIds(), request.foodFileIds());
        return response(packages.findOwned(institution.id(), id));
    }

    @Transactional
    public ServicePackageResponse setStatus(CurrentActor actor, long id, ServiceStatus status) {
        var institution = access.lockOwned(actor);
        var service = requirePresent(packages.lockOwned(institution.id(), id));
        if (status == ServiceStatus.ACTIVE) {
            if (institution.status() != InstitutionStatus.APPROVED || service.nightlyPrice().signum() <= 0) {
                throw new BusinessException(ErrorCode.STATE_CONFLICT);
            }
            if (service.status() != ServiceStatus.ACTIVE && bookableDays(service.id(), institution) == 0) {
                throw new BusinessException(ErrorCode.SERVICE_NOT_BOOKABLE);
            }
        }
        if (service.status() != status) {
            packages.changeStatus(id, status);
        }
        return response(packages.findOwned(institution.id(), id));
    }

    @Transactional
    public ServicePackageResponse archive(CurrentActor actor, long id) {
        var institution = access.lockOwned(actor);
        requirePresent(packages.lockOwned(institution.id(), id));
        if (packages.countOpenOrders(id) > 0) {
            throw new BusinessException(ErrorCode.SERVICE_HAS_OPEN_ORDERS);
        }
        packages.archive(institution.id(), id);
        return response(requirePresent(packages.findArchived(institution.id(), id)));
    }

    @Transactional
    public ServicePackageResponse restore(CurrentActor actor, long id) {
        var institution = access.lockOwned(actor);
        requirePresent(packages.lockArchived(institution.id(), id));
        packages.restore(institution.id(), id);
        return response(requirePresent(packages.findOwned(institution.id(), id)));
    }

    private ServicePackageResponse response(ServicePackageEntity service) {
        return response(service, null, packageMedia.images(service.id()));
    }

    private ServicePackageResponse response(ServicePackageEntity service, Integer bookableDays,
                                            ServicePackageMediaService.Images images) {
        return service.toResponse(json, bookableDays, packageMedia.ownerUrls(images.environment()),
                packageMedia.ownerUrls(images.food()));
    }

    private Map<Long, Integer> coverage(List<ServicePackageEntity> items, InstitutionEntity institution) {
        if (items.isEmpty()) {
            return Map.of();
        }
        var today = LocalDate.now(clock.withZone(ZoneId.of(institution.timeZone())));
        var rows = packages.coverage(items.stream().map(ServicePackageEntity::id).toList(),
                today, today.plusDays(ACTIVATION_WINDOW_DAYS));
        return rows.stream().collect(Collectors.toMap(ServicePackageMapper.CoverageRow::serviceId,
                row -> (int) row.bookableDays()));
    }

    private int bookableDays(long serviceId, InstitutionEntity institution) {
        var today = LocalDate.now(clock.withZone(ZoneId.of(institution.timeZone())));
        return packages.countBookableDays(serviceId, today, today.plusDays(ACTIVATION_WINDOW_DAYS));
    }

    private String cancellationRule(ServicePackageRequest.CancellationRuleOverride override) {
        if (override == null) {
            return null;
        }
        var before = override.beforeCheckInRatio();
        var after = override.afterCheckInRatio();
        if (before == null || after == null || !validRatio(before) || !validRatio(after)
                || (override.version() != null && override.version() < 1)) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        var version = override.version() == null ? 1 : override.version();
        var mode = override.roundingMode() == null ? RoundingMode.HALF_UP : override.roundingMode();
        return json.createObjectNode()
                .put("version", version)
                .put("beforeCheckInRatio", before)
                .put("afterCheckInRatio", after)
                .put("roundingMode", mode.name())
                .toString();
    }

    private static boolean validRatio(BigDecimal ratio) {
        return ratio.signum() >= 0 && ratio.compareTo(BigDecimal.ONE) <= 0;
    }

    private ServicePackageEntity requirePresent(ServicePackageEntity service) {
        if (service == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        return service;
    }
}
