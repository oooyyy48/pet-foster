package com.pawneighbors.foster.institution.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.common.model.StayRange;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.institution.dto.request.InstitutionSearchRequest;
import com.pawneighbors.foster.institution.dto.response.AvailabilityResponse;
import com.pawneighbors.foster.institution.dto.response.InstitutionSearchResponse;
import com.pawneighbors.foster.institution.dto.response.PublicInstitutionResponse;
import com.pawneighbors.foster.institution.dto.response.ServicePackageResponse;
import com.pawneighbors.foster.institution.entity.InstitutionEntity;
import com.pawneighbors.foster.institution.entity.InstitutionSearchRow;
import com.pawneighbors.foster.institution.entity.ServicePackageEntity;
import com.pawneighbors.foster.institution.mapper.InstitutionMapper;
import com.pawneighbors.foster.institution.mapper.InstitutionSearchMapper;
import com.pawneighbors.foster.institution.mapper.PublicInstitutionMediaMapper;
import com.pawneighbors.foster.media.entity.MediaFile;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
@Transactional(readOnly = true)
public class InstitutionSearchService {
    private final InstitutionSearchMapper search;
    private final InstitutionMapper institutions;
    private final ServiceCapacityService capacity;
    private final ObjectMapper json;
    private final PublicInstitutionMediaMapper images;
    private final ServicePackageMediaService packageMedia;
    private final Clock clock;

    public InstitutionSearchService(InstitutionSearchMapper search, InstitutionMapper institutions,
                                    ServiceCapacityService capacity, PublicInstitutionMediaMapper images,
                                    ServicePackageMediaService packageMedia, ObjectMapper json, Clock clock) {
        this.search = search;
        this.institutions = institutions;
        this.capacity = capacity;
        this.packageMedia = packageMedia;
        this.json = json;
        this.images = images;
        this.clock = clock;
    }

    public PageResult<InstitutionSearchResponse> search(InstitutionSearchRequest query, long page, long pageSize) {
        validate(query);
        var range = query.checkIn() == null && query.checkOut() == null ? null : new StayRange(query.checkIn(), query.checkOut());
        String keyword = query.keyword() == null || query.keyword().isBlank() ? null : "%"
                + query.keyword().strip().replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
        var now = clock.instant();
        var excludedZones = range == null ? List.<String>of() : search.activeTimeZones().stream()
                .filter(zone -> range.checkIn().isBefore(now.atZone(ZoneId.of(zone)).toLocalDate())).toList();
        var result = search.search(new Page<>(page, pageSize), query, range, keyword, excludedZones);
        return new PageResult<>(result.getRecords().stream().map(InstitutionSearchRow::toResponse).toList(),
                result.getTotal(), page, pageSize);
    }

    public PublicInstitutionResponse detail(long id) {
        var institution = requirePublicInstitution(id);
        var packages = search.publicPackages(id);
        var serviceImages = packageMedia.imagesByService(packages.stream().map(ServicePackageEntity::id).toList());
        var services = packages.stream()
                .map(service -> publicResponse(service,
                        serviceImages.getOrDefault(service.id(), ServicePackageMediaService.Images.EMPTY)))
                .toList();
        var photos = institutions.mediaIds(id).stream().map(file -> "/api/v1/institutions/" + id + "/media/" + file).toList();
        return new PublicInstitutionResponse(Long.toString(id), institution.name(), institution.description(),
                institution.cityCode(), institution.address(), institution.longitude(), institution.latitude(), institution.coordinateSystem(), institution.timeZone(),
                json.readTree(institution.openingHours()), institution.ratingAvg(), institution.ratingCount(), photos, services);
    }

    public MediaFile requirePublicImage(long institutionId, long fileId) {
        var file = images.findPublic(institutionId, fileId);
        if (file == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        return file;
    }

    public ServicePackageEntity requirePublicPackage(long id) {
        var service = search.publicPackage(id);
        if (service == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        return service;
    }

    public ServicePackageResponse packageDetail(long id) {
        var service = requirePublicPackage(id);
        return publicResponse(service, packageMedia.images(id));
    }

    public MediaFile requirePublicPackageImage(long serviceId, long fileId) {
        return packageMedia.requirePublicFile(serviceId, fileId);
    }

    private ServicePackageResponse publicResponse(ServicePackageEntity service,
                                                  ServicePackageMediaService.Images images) {
        return service.toResponse(json, null,
                packageMedia.publicUrls(service.id(), images.environment()),
                packageMedia.publicUrls(service.id(), images.food()));
    }

    public AvailabilityResponse availability(long serviceId, StayRange range) {
        var service = requirePublicPackage(serviceId);
        String timeZone = requirePublicInstitution(service.institutionId()).timeZone();
        if (range.checkIn().isBefore(LocalDate.now(clock.withZone(ZoneId.of(timeZone))))) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        var days = capacity.days(serviceId, range).stream()
                .map(day -> new AvailabilityResponse.Day(day.stayDate(), day.open(), day.available())).toList();
        int available = days.stream().mapToInt(AvailabilityResponse.Day::available).min().orElseThrow();
        return new AvailabilityResponse(Long.toString(serviceId), timeZone, range.checkIn(), range.checkOut(),
                available > 0, available, days);
    }

    public InstitutionEntity requirePublicInstitution(long id) {
        var institution = search.publicInstitution(id);
        if (institution == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        return institution;
    }

    private void validate(InstitutionSearchRequest query) {
        boolean coordinates = query.latitude() != null && query.longitude() != null;
        boolean anyBounds = query.west() != null || query.south() != null || query.east() != null || query.north() != null;
        boolean validBounds = query.west() != null && query.south() != null && query.east() != null && query.north() != null
                && query.west().compareTo(query.east()) < 0 && query.south().compareTo(query.north()) < 0;
        if ((query.latitude() == null) != (query.longitude() == null)
                || (anyBounds && (!validBounds || coordinates))
                || ((coordinates || anyBounds) && !"GCJ02".equals(query.coordinateSystem()))
                || (!coordinates && (query.radiusKm() != null || query.sort() == InstitutionSearchRequest.Sort.DISTANCE))
                || (query.minPrice() != null && query.maxPrice() != null && query.minPrice().compareTo(query.maxPrice()) > 0)) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
    }
}
