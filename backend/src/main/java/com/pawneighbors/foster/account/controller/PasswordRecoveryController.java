package com.pawneighbors.foster.account.controller;

import com.pawneighbors.foster.account.service.PasswordRecoveryService;
import com.pawneighbors.foster.common.web.ApiResponse;
import com.pawneighbors.foster.security.principal.CurrentActor;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class PasswordRecoveryController {
    private final PasswordRecoveryService recovery;

    public PasswordRecoveryController(PasswordRecoveryService recovery) {
        this.recovery = recovery;
    }

    @PostMapping("/auth/recovery/complete")
    public ResponseEntity<ApiResponse<Void>> complete(@Valid @RequestBody Complete input) {
        recovery.complete(input.recoveryCode(), input.newPassword(), input.confirmPassword());
        return noStore(null);
    }

    @GetMapping("/me/recovery-code")
    public ResponseEntity<ApiResponse<Status>> status(@AuthenticationPrincipal CurrentActor actor) {
        return noStore(new Status(recovery.configured(actor)));
    }

    @PostMapping("/me/recovery-code")
    public ResponseEntity<ApiResponse<Issued>> issue(@AuthenticationPrincipal CurrentActor actor,
                                                     @Valid @RequestBody Issue input) {
        return noStore(new Issued(recovery.issue(actor, input.currentPassword())));
    }

    private static <T> ResponseEntity<ApiResponse<T>> noStore(T data) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.success(data));
    }

    public record Complete(@NotBlank @Size(max = 64) String recoveryCode,
                           @NotBlank @Size(min = 8, max = 72) String newPassword,
                           @NotBlank @Size(max = 72) String confirmPassword) {}
    public record Issue(@NotBlank @Size(max = 72) String currentPassword) {}
    public record Status(boolean configured) {}
    public record Issued(String recoveryCode) {}
}
