package com.vehiclecare360.identity;

import com.vehiclecare360.common.api.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public ApiResponse<AuthService.AuthResponse> login(@Valid @RequestBody LoginRequest req, HttpServletRequest httpReq) {
        return ApiResponse.ok(authService.login(req.email(), req.password(), httpReq.getRemoteAddr()));
    }

    @PostMapping("/refresh")
    public ApiResponse<AuthService.AuthResponse> refresh(@Valid @RequestBody RefreshRequest req) {
        return ApiResponse.ok(authService.refresh(req.refreshToken()));
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(@RequestBody(required = false) RefreshRequest req) {
        if (req != null) {
            authService.logout(req.refreshToken());
        }
        return ApiResponse.okMessage("Logged out");
    }

    @GetMapping("/me")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<AuthService.UserProfileDto> me() {
        return ApiResponse.ok(authService.currentProfile());
    }

    @PatchMapping("/me/language")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<AuthService.UserProfileDto> updateLanguage(@Valid @RequestBody LanguageRequest req) {
        return ApiResponse.ok(authService.updateLanguage(req.language()));
    }

    public record LoginRequest(@NotBlank @Email String email, @NotBlank String password) {}
    public record RefreshRequest(@NotBlank String refreshToken) {}
    public record LanguageRequest(@NotBlank String language) {}
}
