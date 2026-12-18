package com.vehiclecare360.identity;

import com.vehiclecare360.branch.Branch;
import com.vehiclecare360.branch.BranchRepository;
import com.vehiclecare360.common.tenant.TenantContext;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final BranchRepository branchRepository;

    public JwtAuthenticationFilter(JwtService jwtService, UserRepository userRepository, BranchRepository branchRepository) {
        this.jwtService = jwtService;
        this.userRepository = userRepository;
        this.branchRepository = branchRepository;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        try {
            String authHeader = request.getHeader("Authorization");
            if (authHeader != null && authHeader.startsWith("Bearer ")) {
                String token = authHeader.substring(7);
                try {
                    Claims claims = jwtService.parseAndValidate(token);
                    UUID userId = UUID.fromString(claims.getSubject());
                    User user = userRepository.findById(userId).orElse(null);
                    if (user != null && user.isActive()) {
                        UserPrincipal principal = new UserPrincipal(user);
                        UUID activeBranchId = resolveBranchId(request, principal);
                        if (activeBranchId == null) {
                            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                            response.getWriter().write("{\"success\":false,\"error\":{\"code\":\"BRANCH_FORBIDDEN\",\"message\":\"Access to selected branch is denied\"}}");
                            return;
                        }

                        var auth = new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
                        SecurityContextHolder.getContext().setAuthentication(auth);

                        TenantContext.set(new TenantContext.TenantInfo(
                                principal.getOrganizationId(),
                                activeBranchId,
                                principal.getUserId(),
                                principal.getEmail(),
                                principal.getRoleCodes(),
                                principal.getPermissionCodes(),
                                resolveAllowedBranchIds(principal),
                                request.getRemoteAddr()
                        ));
                    }
                } catch (JwtException | IllegalArgumentException ignored) {
                    SecurityContextHolder.clearContext();
                }
            }
            filterChain.doFilter(request, response);
        } finally {
            TenantContext.clear();
        }
    }

    private Set<UUID> resolveAllowedBranchIds(UserPrincipal principal) {
        if (principal.getRoleCodes().contains("OWNER")) {
            return branchRepository.findByOrganizationIdOrderByPrimaryDescNameAsc(principal.getOrganizationId())
                    .stream().map(Branch::getId).collect(java.util.stream.Collectors.toSet());
        }
        return principal.getBranchIds();
    }

    private UUID resolveBranchId(HttpServletRequest request, UserPrincipal principal) {
        String header = request.getHeader("X-Branch-Id");
        boolean isOwner = principal.getRoleCodes().contains("OWNER");
        if (header != null && !header.isBlank()) {
            UUID requestedBranchId;
            try {
                requestedBranchId = UUID.fromString(header.trim());
            } catch (IllegalArgumentException e) {
                return null;
            }
            var branchOpt = branchRepository.findByIdAndOrganizationId(requestedBranchId, principal.getOrganizationId());
            if (branchOpt.isEmpty()) {
                return null;
            }
            if (isOwner || principal.getBranchIds().contains(requestedBranchId)) {
                return requestedBranchId;
            }
            return null;
        }
        if (principal.getPrimaryBranchId() != null) {
            return principal.getPrimaryBranchId();
        }
        if (!principal.getBranchIds().isEmpty()) {
            return principal.getBranchIds().iterator().next();
        }
        List<Branch> orgBranches = branchRepository.findByOrganizationIdOrderByPrimaryDescNameAsc(principal.getOrganizationId());
        return orgBranches.isEmpty() ? null : orgBranches.get(0).getId();
    }
}
