package com.pawneighbors.foster.institution.service;

import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.institution.dto.request.ServicePackageRequest;
import com.pawneighbors.foster.institution.mapper.ServicePackageMediaMapper;
import com.pawneighbors.foster.media.entity.MediaFile;
import com.pawneighbors.foster.media.model.MediaPurpose;
import com.pawneighbors.foster.media.service.MediaService;
import com.pawneighbors.foster.security.principal.CurrentActor;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ServicePackageMediaService {
    private static final String ENVIRONMENT = "ENVIRONMENT";
    private static final String FOOD = "FOOD";

    private final ServicePackageMediaMapper mediaLinks;
    private final MediaService files;

    public ServicePackageMediaService(ServicePackageMediaMapper mediaLinks, MediaService files) {
        this.mediaLinks = mediaLinks;
        this.files = files;
    }

    public Map<Long, Images> imagesByService(Collection<Long> serviceIds) {
        if (serviceIds.isEmpty()) {
            return Map.of();
        }
        var ids = List.copyOf(serviceIds);
        Map<Long, List<Long>> environment = new HashMap<>();
        Map<Long, List<Long>> food = new HashMap<>();
        for (var link : mediaLinks.findByServiceIds(ids)) {
            var target = ENVIRONMENT.equals(link.category()) ? environment : food;
            target.computeIfAbsent(link.serviceId(), ignored -> new ArrayList<>()).add(link.fileId());
        }
        return ids.stream().distinct().collect(Collectors.toMap(Function.identity(),
                id -> new Images(List.copyOf(environment.getOrDefault(id, List.of())),
                        List.copyOf(food.getOrDefault(id, List.of())))));
    }

    public Images images(long serviceId) {
        return imagesByService(List.of(serviceId)).getOrDefault(serviceId, new Images(List.of(), List.of()));
    }

    public List<String> ownerUrls(List<Long> fileIds) {
        return fileIds.stream().map(id -> "/api/v1/media/" + id).toList();
    }

    public List<String> publicUrls(long serviceId, List<Long> fileIds) {
        return fileIds.stream().map(id -> "/api/v1/services/" + serviceId + "/media/" + id).toList();
    }

    @Transactional
    public void replace(CurrentActor actor, long serviceId, List<Long> environmentFileIds, List<Long> foodFileIds) {
        var environment = environmentFileIds == null ? List.<Long>of() : environmentFileIds;
        var food = foodFileIds == null ? List.<Long>of() : foodFileIds;
        if (environment.size() > ServicePackageRequest.MAX_IMAGES_PER_GROUP
                || food.size() > ServicePackageRequest.MAX_IMAGES_PER_GROUP) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        var allIds = new HashSet<Long>();
        allIds.addAll(environment);
        allIds.addAll(food);
        if (allIds.contains(null) || allIds.size() != environment.size() + food.size()) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        for (long id : allIds.stream().sorted().toList()) {
            files.requireOwnedUpload(actor.id(), id, MediaPurpose.SERVICE_PACKAGE_IMAGE);
            Long attachedTo = mediaLinks.attachedServiceId(id);
            if (attachedTo != null && attachedTo != serviceId) {
                throw new BusinessException(ErrorCode.STATE_CONFLICT);
            }
        }
        mediaLinks.remove(serviceId);
        insertAll(serviceId, ENVIRONMENT, environment);
        insertAll(serviceId, FOOD, food);
    }

    public MediaFile requirePublicFile(long serviceId, long fileId) {
        var file = mediaLinks.findPublic(serviceId, fileId);
        if (file == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        return file;
    }

    private void insertAll(long serviceId, String category, List<Long> fileIds) {
        for (int position = 0; position < fileIds.size(); position++) {
            mediaLinks.insert(serviceId, fileIds.get(position), category, position);
        }
    }

    public record Images(List<Long> environment, List<Long> food) {
        public static final Images EMPTY = new Images(List.of(), List.of());
    }
}
