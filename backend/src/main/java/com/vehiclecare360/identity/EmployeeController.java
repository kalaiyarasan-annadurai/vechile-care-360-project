package com.vehiclecare360.identity;

import com.vehiclecare360.audit.AuditService;
import com.vehiclecare360.branch.BranchRepository;
import com.vehiclecare360.common.api.ApiResponse;
import com.vehiclecare360.common.exception.BusinessException;
import com.vehiclecare360.common.exception.ConflictException;
import com.vehiclecare360.common.exception.ResourceNotFoundException;
import com.vehiclecare360.common.tenant.TenantContext;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1")
public class EmployeeController {
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final BranchRepository branchRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;

    public EmployeeController(
            UserRepository userRepository,
            RoleRepository roleRepository,
            BranchRepository branchRepository,
            PasswordEncoder passwordEncoder,
            AuditService auditService
    ) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.branchRepository = branchRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
    }

    @GetMapping("/roles")
    @PreAuthorize("hasAuthority('EMPLOYEE_MANAGE')")
    public ApiResponse<List<RoleDto>> listRoles() {
        return ApiResponse.ok(roleRepository.findAll().stream()
                .map(r -> new RoleDto(r.getId(), r.getCode(), r.getName(), r.getDescription(),
                        r.getPermissions().stream().map(Permission::getCode).sorted().toList()))
                .toList());
    }

    @GetMapping("/employees")
    @PreAuthorize("hasAnyAuthority('EMPLOYEE_MANAGE','JOBCARD_UPDATE','WASH_MANAGE')")
    public ApiResponse<List<EmployeeDto>> listEmployees(@RequestParam(required = false) String role) {
        UUID orgId = TenantContext.getOrganizationId();
        List<User> users = userRepository.findByOrganizationIdOrderByFullNameAsc(orgId);
        if (role != null && !role.isBlank()) {
            String targetRole = role.trim().toUpperCase();
            users = users.stream()
                    .filter(u -> u.getRoles().stream().anyMatch(r -> r.getCode().equals(targetRole)))
                    .toList();
        }
        return ApiResponse.ok(users.stream().map(EmployeeDto::from).toList());
    }

    @PostMapping("/employees")
    @PreAuthorize("hasAuthority('EMPLOYEE_MANAGE')")
    public ApiResponse<EmployeeDto> create(@Valid @RequestBody CreateEmployeeRequest req) {
        UUID orgId = TenantContext.getOrganizationId();
        if (userRepository.existsByEmailIgnoreCase(req.email().trim())) {
            throw new ConflictException("Email already registered");
        }
        if (req.roleCodes().contains("OWNER") && !TenantContext.isOwner()) {
            throw new BusinessException("FORBIDDEN_ROLE", "Only an Owner can assign the OWNER role", HttpStatus.FORBIDDEN);
        }

        User user = new User();
        user.setOrganizationId(orgId);
        user.setFullName(req.fullName().trim());
        user.setEmail(req.email().trim().toLowerCase());
        user.setMobile(req.mobile());
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setPreferredLanguage(req.preferredLanguage() != null ? req.preferredLanguage() : "en");
        user.setActive(true);

        applyRolesAndBranches(user, orgId, req.roleCodes(), req.branchIds(), req.primaryBranchId());
        user = userRepository.save(user);

        auditService.log("EMPLOYEE_CREATED", "USER", user.getId().toString(),
                "Created employee " + user.getEmail() + " with roles " + req.roleCodes());
        return ApiResponse.ok(EmployeeDto.from(user));
    }

    @PutMapping("/employees/{id}")
    @PreAuthorize("hasAuthority('EMPLOYEE_MANAGE')")
    public ApiResponse<EmployeeDto> update(@PathVariable UUID id, @Valid @RequestBody UpdateEmployeeRequest req) {
        UUID orgId = TenantContext.getOrganizationId();
        User user = userRepository.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));

        if (req.roleCodes().contains("OWNER") && !TenantContext.isOwner()) {
            throw new BusinessException("FORBIDDEN_ROLE", "Only an Owner can assign the OWNER role", HttpStatus.FORBIDDEN);
        }

        user.setFullName(req.fullName().trim());
        user.setMobile(req.mobile());
        if (req.active() != null) {
            user.setActive(req.active());
        }
        if (req.password() != null && !req.password().isBlank()) {
            user.setPasswordHash(passwordEncoder.encode(req.password()));
        }
        applyRolesAndBranches(user, orgId, req.roleCodes(), req.branchIds(), req.primaryBranchId());
        user = userRepository.save(user);

        auditService.log("EMPLOYEE_UPDATED", "USER", user.getId().toString(),
                "Updated employee " + user.getEmail() + " roles=" + req.roleCodes());
        return ApiResponse.ok(EmployeeDto.from(user));
    }

    private void applyRolesAndBranches(User user, UUID orgId, Set<String> roleCodes, Set<UUID> branchIds, UUID primaryBranchId) {
        Set<Role> roles = roleCodes.stream()
                .map(code -> roleRepository.findByCode(code.toUpperCase())
                        .orElseThrow(() -> new BusinessException("INVALID_ROLE", "Unknown role: " + code)))
                .collect(Collectors.toSet());
        user.getRoles().clear();
        user.getRoles().addAll(roles);

        Set<UUID> validBranches = branchIds != null && !branchIds.isEmpty()
                ? branchIds
                : Set.of(TenantContext.getBranchId());
        for (UUID bId : validBranches) {
            branchRepository.findByIdAndOrganizationId(bId, orgId)
                    .orElseThrow(() -> new BusinessException("INVALID_BRANCH", "Invalid branch ID: " + bId));
        }
        user.getBranchIds().clear();
        user.getBranchIds().addAll(validBranches);

        UUID resolvedPrimary = primaryBranchId != null ? primaryBranchId : validBranches.iterator().next();
        user.setPrimaryBranchId(resolvedPrimary);
    }

    public record RoleDto(UUID id, String code, String name, String description, List<String> permissions) {}

    public record CreateEmployeeRequest(
            @NotBlank String fullName,
            @NotBlank @Email String email,
            String mobile,
            @NotBlank String password,
            String preferredLanguage,
            @NotEmpty Set<String> roleCodes,
            Set<UUID> branchIds,
            UUID primaryBranchId
    ) {}

    public record UpdateEmployeeRequest(
            @NotBlank String fullName,
            String mobile,
            String password,
            Boolean active,
            @NotEmpty Set<String> roleCodes,
            Set<UUID> branchIds,
            UUID primaryBranchId
    ) {}

    public record EmployeeDto(
            UUID id, String fullName, String email, String mobile, String preferredLanguage,
            boolean active, UUID primaryBranchId, Set<String> roles, Set<UUID> branchIds
    ) {
        public static EmployeeDto from(User u) {
            return new EmployeeDto(
                    u.getId(), u.getFullName(), u.getEmail(), u.getMobile(), u.getPreferredLanguage(),
                    u.isActive(), u.getPrimaryBranchId(),
                    u.getRoles().stream().map(Role::getCode).collect(Collectors.toSet()),
                    Set.copyOf(u.getBranchIds())
            );
        }
    }
}
