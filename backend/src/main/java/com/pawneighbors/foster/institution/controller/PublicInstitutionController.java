package com.pawneighbors.foster.institution.controller;

import com.pawneighbors.foster.common.model.StayRange;
import com.pawneighbors.foster.common.web.ApiResponse;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.institution.dto.request.InstitutionSearchRequest;
import com.pawneighbors.foster.institution.dto.response.AvailabilityResponse;
import com.pawneighbors.foster.institution.dto.response.InstitutionSearchResponse;
import com.pawneighbors.foster.institution.dto.response.PublicInstitutionResponse;
import com.pawneighbors.foster.institution.dto.response.ServicePackageResponse;
import com.pawneighbors.foster.institution.service.InstitutionSearchService;
import com.pawneighbors.foster.media.service.MediaService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import java.time.LocalDate;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class PublicInstitutionController {
    private final InstitutionSearchService institutions;
    private final MediaService media;

    public PublicInstitutionController(InstitutionSearchService institutions, MediaService media) {
        this.institutions = institutions;
        this.media = media;
    }

    @GetMapping("/institutions")
    public ApiResponse<PageResult<InstitutionSearchResponse>> search(@Valid @ModelAttribute InstitutionSearchRequest query,
            @RequestParam(defaultValue = "1") @Positive @Max(100000) long page,
            @RequestParam(defaultValue = "20") @Positive @Max(100) long pageSize) {
        return ApiResponse.success(institutions.search(query, page, pageSize));
    }

    @GetMapping("/institutions/{id}")
    public ApiResponse<PublicInstitutionResponse> detail(@PathVariable @Positive long id) {
        return ApiResponse.success(institutions.detail(id));
    }

    @GetMapping("/institutions/{id}/media/{fileId}")
    public ResponseEntity<Resource> image(@PathVariable @Positive long id, @PathVariable @Positive long fileId) {
        var file = institutions.requirePublicImage(id, fileId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.parseMediaType(file.mimeType()))
                .body(media.resource(file));
    }

    @GetMapping("/services/{id}/media/{fileId}")
    public ResponseEntity<Resource> serviceImage(@PathVariable @Positive long id, @PathVariable @Positive long fileId) {
        var file = institutions.requirePublicPackageImage(id, fileId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.parseMediaType(file.mimeType()))
                .body(media.resource(file));
    }

    @GetMapping("/services/{id}")
    public ApiResponse<ServicePackageResponse> service(@PathVariable @Positive long id) {
        return ApiResponse.success(institutions.packageDetail(id));
    }

    @GetMapping("/services/{id}/availability")
    public ApiResponse<AvailabilityResponse> availability(@PathVariable @Positive long id,
            @RequestParam LocalDate checkIn, @RequestParam LocalDate checkOut) {
        return ApiResponse.success(institutions.availability(id, new StayRange(checkIn, checkOut)));
    }
}
