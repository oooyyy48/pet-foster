package com.pawneighbors.foster.institution.service;

import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.common.model.StayRange;
import com.pawneighbors.foster.institution.dto.request.DayCapacityRequest;
import com.pawneighbors.foster.institution.dto.response.CapacityDayResponse;
import com.pawneighbors.foster.institution.entity.CapacityDayEntity;
import com.pawneighbors.foster.institution.mapper.ServiceCapacityDayMapper;
import com.pawneighbors.foster.institution.mapper.ServicePackageMapper;
import com.pawneighbors.foster.security.principal.CurrentActor;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ServiceCapacityService {
    private final InstitutionAccess access;
    private final ServicePackageMapper packages;
    private final ServiceCapacityDayMapper capacity;
    private final Clock clock;

    public ServiceCapacityService(InstitutionAccess access, ServicePackageMapper packages,
                                  ServiceCapacityDayMapper capacity, Clock clock) {
        this.access = access;
        this.packages = packages;
        this.capacity = capacity;
        this.clock = clock;
    }

    public List<CapacityDayResponse> list(CurrentActor actor, long serviceId, StayRange range) {
        var institution = access.getOwned(actor);
        if (packages.findOwned(institution.id(), serviceId) == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        return days(serviceId, range);
    }

    @Transactional
    public List<CapacityDayResponse> set(CurrentActor actor, long serviceId, DayCapacityRequest request) {
        var range = new StayRange(request.checkIn(), request.checkOut());
        var institution = access.lockOwned(actor);
        var service = packages.lockOwned(institution.id(), serviceId);
        if (service == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        if (range.checkIn().isBefore(LocalDate.now(clock.withZone(ZoneId.of(institution.timeZone()))))) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        var current = byDate(capacity.lockRange(serviceId, range));
        Integer requested = request.capacity();
        if (requested != null && current.values().stream().anyMatch(day -> day.reserved() > requested)) {
            throw new BusinessException(ErrorCode.CAPACITY_CONFLICT);
        }
        for (LocalDate date : range.dates().toList()) {
            if (!current.containsKey(date)) {
                capacity.open(serviceId, date, requested == null ? service.defaultCapacity() : requested);
            } else if (requested != null && current.get(date).capacity() != requested) {
                capacity.changeCapacity(serviceId, date, requested);
            }
        }
        return days(serviceId, range);
    }

    public List<CapacityDayResponse> days(long serviceId, StayRange range) {
        var opened = byDate(capacity.findRange(serviceId, range));
        return range.dates().map(date -> {
            var day = opened.get(date);
            return day == null ? new CapacityDayResponse(date, false, 0, 0, 0)
                    : new CapacityDayResponse(date, true, day.capacity(), day.reserved(), day.capacity() - day.reserved());
        }).toList();
    }

    private Map<LocalDate, CapacityDayEntity> byDate(List<CapacityDayEntity> rows) {
        return rows.stream().collect(Collectors.toMap(CapacityDayEntity::stayDate, Function.identity()));
    }
}
