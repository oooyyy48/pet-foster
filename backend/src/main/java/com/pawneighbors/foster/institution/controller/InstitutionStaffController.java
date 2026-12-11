package com.pawneighbors.foster.institution.controller;

import com.pawneighbors.foster.common.web.ApiResponse;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.institution.service.InstitutionStaffService;
import com.pawneighbors.foster.institution.service.InstitutionStaffService.Staff;
import com.pawneighbors.foster.institution.service.InstitutionStaffService.TemporaryPassword;
import com.pawneighbors.foster.security.principal.CurrentActor;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class InstitutionStaffController {
    private final InstitutionStaffService staff;

    public InstitutionStaffController(InstitutionStaffService staff) { this.staff = staff; }

    public record Create(@NotBlank @Size(max = 32) String phone, @NotBlank @Size(max = 80) String nickname) {}
    public record Status(@NotNull Boolean disabled) {}
    public record Password(@NotBlank @Size(max = 72) String currentPassword,
                           @NotBlank @Size(max = 72) String newPassword,
                           @NotBlank @Size(max = 72) String confirmPassword) {
        @Override public String toString() { return "Password[redacted]"; }
    }

    @GetMapping("/institution/staff")
    public ApiResponse<PageResult<Staff>> list(@AuthenticationPrincipal CurrentActor actor,
            @RequestParam(defaultValue = "1") @Positive @Max(100000) long page,
            @RequestParam(defaultValue = "20") @Positive @Max(100) long pageSize) {
        return ApiResponse.success(staff.list(actor, page, pageSize));
    }

    @PostMapping("/institution/staff")
    public ResponseEntity<ApiResponse<TemporaryPassword>> create(@AuthenticationPrincipal CurrentActor actor,
                                                                  @Valid @RequestBody Create input) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(staff.create(actor, input.phone(), input.nickname())));
    }

    @PatchMapping("/institution/staff/{id}/status")
    public ApiResponse<Staff> status(@AuthenticationPrincipal CurrentActor actor, @PathVariable @Positive long id,
                                     @Valid @RequestBody Status input) {
        return ApiResponse.success(staff.setDisabled(actor, id, input.disabled()));
    }

    @PostMapping("/institution/staff/{id}/password-reset")
    public ResponseEntity<ApiResponse<TemporaryPassword>> reset(@AuthenticationPrincipal CurrentActor actor,
                                                                 @PathVariable @Positive long id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.success(staff.resetPassword(actor, id)));
    }

    @PostMapping("/me/password")
    public ResponseEntity<ApiResponse<Void>> password(@AuthenticationPrincipal CurrentActor actor, @Valid @RequestBody Password input) {
        staff.changePassword(actor, input.currentPassword(), input.newPassword(), input.confirmPassword());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.success(null));
    }
}
