package com.vehiclecare360.identity;

import com.vehiclecare360.audit.AuditService;
import com.vehiclecare360.branch.Branch;
import com.vehiclecare360.branch.BranchRepository;
import com.vehiclecare360.common.exception.BusinessException;
import com.vehiclecare360.common.exception.ResourceNotFoundException;
import com.vehiclecare360.common.tenant.TenantContext;
import com.vehiclecare360.organization.Organization;
import com.vehiclecare360.organization.OrganizationRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class AuthService {
    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final OrganizationRepository organizationRepository;
    private final BranchRepository branchRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final LoginRateLimiter rateLimiter;
    private final AuditService auditService;

    public AuthService(
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            OrganizationRepository organizationRepository,
            BranchRepository branchRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            LoginRateLimiter rateLimiter,
            AuditService auditService
    ) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.organizationRepository = organizationRepository;
        this.branchRepository = branchRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.rateLimiter = rateLimiter;
        this.auditService = auditService;
    }

    @Transactional
    public AuthResponse login(String email, String password, String clientIp) {
        String rateKey = (clientIp != null ? clientIp : "unknown") + ":" + email.toLowerCase();
        if (!rateLimiter.allow(rateKey)) {
            throw new BusinessException("RATE_LIMITED", "Too many login attempts. Please try again in a minute.", HttpStatus.TOO_MANY_REQUESTS);
        }

        User user = userRepository.findByEmailIgnoreCase(email.trim())
                .orElseThrow(() -> new BusinessException("INVALID_CREDENTIALS", "Invalid email or password", HttpStatus.UNAUTHORIZED));
        if (!user.isActive() || !passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new BusinessException("INVALID_CREDENTIALS", "Invalid email or password", HttpStatus.UNAUTHORIZED);
        }

        rateLimiter.reset(rateKey);
        user.setLastLoginAt(Instant.now());
        userRepository.save(user);

        AuthResponse response = issueTokens(user);
        auditService.logForOrg(user.getOrganizationId(), user.getPrimaryBranchId(), user.getId(),
                user.getEmail(), clientIp, "USER_LOGIN", "USER", user.getId().toString(),
                "User signed in", null);
        return response;
    }

    @Transactional
    public AuthResponse refresh(String rawRefreshToken) {
        String hash = jwtService.hashToken(rawRefreshToken);
        RefreshToken existing = refreshTokenRepository.findByTokenHash(hash)
                .orElseThrow(() -> new BusinessException("INVALID_REFRESH_TOKEN", "Invalid refresh token", HttpStatus.UNAUTHORIZED));

        if (existing.isRevoked() || existing.getExpiresAt().isBefore(Instant.now())) {
            throw new BusinessException("INVALID_REFRESH_TOKEN", "Refresh token expired or revoked", HttpStatus.UNAUTHORIZED);
        }

        existing.setRevoked(true);
        refreshTokenRepository.save(existing);

        User user = userRepository.findById(existing.getUserId())
                .orElseThrow(() -> new BusinessException("INVALID_REFRESH_TOKEN", "User not found", HttpStatus.UNAUTHORIZED));
        if (!user.isActive()) {
            throw new BusinessException("USER_DISABLED", "Account is inactive", HttpStatus.FORBIDDEN);
        }
        return issueTokens(user);
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) return;
        String hash = jwtService.hashToken(rawRefreshToken);
        refreshTokenRepository.findByTokenHash(hash).ifPresent(rt -> {
            rt.setRevoked(true);
            refreshTokenRepository.save(rt);
        });
    }

    @Transactional(readOnly = true)
    public UserProfileDto currentProfile() {
        User user = userRepository.findById(TenantContext.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        return toUserProfile(user);
    }

    @Transactional
    public UserProfileDto updateLanguage(String language) {
        String lang = ("ta".equalsIgnoreCase(language)) ? "ta" : "en";
        User user = userRepository.findById(TenantContext.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        user.setPreferredLanguage(lang);
        userRepository.save(user);
        return toUserProfile(user);
    }

    private AuthResponse issueTokens(User user) {
        UserPrincipal principal = new UserPrincipal(user);
        String accessToken = jwtService.generateAccessToken(principal);
        String rawRefresh = jwtService.generateRawRefreshToken();

        RefreshToken rt = new RefreshToken();
        rt.setUserId(user.getId());
        rt.setTokenHash(jwtService.hashToken(rawRefresh));
        rt.setExpiresAt(Instant.now().plusMillis(jwtService.getRefreshExpirationMs()));
        refreshTokenRepository.save(rt);

        return new AuthResponse(accessToken, rawRefresh, toUserProfile(user));
    }

    private UserProfileDto toUserProfile(User user) {
        UserPrincipal principal = new UserPrincipal(user);
        Organization org = organizationRepository.findById(user.getOrganizationId()).orElse(null);
        List<Branch> allBranches = branchRepository.findByOrganizationIdOrderByPrimaryDescNameAsc(user.getOrganizationId());
        boolean isOwner = principal.getRoleCodes().contains("OWNER");
        List<BranchSummary> branches = allBranches.stream()
                .filter(b -> isOwner || user.getBranchIds().contains(b.getId()))
                .map(b -> new BranchSummary(b.getId(), b.getCode(), b.getName(), b.getStateCode(), b.getState(), b.isPrimary()))
                .toList();

        UUID defaultBranchId = user.getPrimaryBranchId();
        if (defaultBranchId == null && !branches.isEmpty()) {
            defaultBranchId = branches.get(0).id();
        }

        return new UserProfileDto(
                user.getId(),
                user.getOrganizationId(),
                org != null ? org.getName() : "Organization",
                defaultBranchId,
                user.getFullName(),
                user.getEmail(),
                user.getMobile(),
                user.getPreferredLanguage(),
                principal.getRoleCodes(),
                principal.getPermissionCodes(),
                branches
        );
    }

    public record AuthResponse(String accessToken, String refreshToken, UserProfileDto user) {}

    public record BranchSummary(UUID id, String code, String name, String stateCode, String state, boolean primary) {}

    public record UserProfileDto(
            UUID id,
            UUID organizationId,
            String organizationName,
            UUID primaryBranchId,
            String fullName,
            String email,
            String mobile,
            String preferredLanguage,
            Set<String> roles,
            Set<String> permissions,
            List<BranchSummary> branches
    ) {}
}
