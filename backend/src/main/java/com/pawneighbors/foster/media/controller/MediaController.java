package com.pawneighbors.foster.media.controller;

import com.pawneighbors.foster.common.web.ApiResponse;
import com.pawneighbors.foster.media.dto.response.MediaResponse;
import com.pawneighbors.foster.media.entity.MediaFile;
import com.pawneighbors.foster.media.model.MediaPurpose;
import com.pawneighbors.foster.media.service.MediaService;
import com.pawneighbors.foster.security.principal.CurrentActor;
import jakarta.validation.constraints.Positive;
import java.io.IOException;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/media")
public class MediaController {
    private final MediaService media;

    public MediaController(MediaService media) {
        this.media = media;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<MediaResponse> upload(@AuthenticationPrincipal CurrentActor actor,
            @RequestParam MediaPurpose purpose, @RequestParam MultipartFile file) throws IOException {
        return ApiResponse.success(media.upload(actor, purpose, file));
    }

    @GetMapping("/{id}")
    public ResponseEntity<Resource> get(@AuthenticationPrincipal CurrentActor actor, @PathVariable @Positive long id) {
        MediaFile file = media.privateFile(actor, id);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment")
                .contentType(MediaType.parseMediaType(file.mimeType()))
                .body(media.resource(file));
    }
}
