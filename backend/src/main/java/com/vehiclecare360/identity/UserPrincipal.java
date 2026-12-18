package com.vehiclecare360.identity;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.*;
import java.util.stream.Collectors;

public class UserPrincipal implements UserDetails {
    private final UUID userId;
    private final UUID organizationId;
    private final UUID primaryBranchId;
    private final String fullName;
    private final String email;
    private final String passwordHash;
    private final String preferredLanguage;
    private final boolean active;
    private final Set<String> roleCodes;
    private final Set<String> permissionCodes;
    private final Set<UUID> branchIds;
    private final Collection<? extends GrantedAuthority> authorities;

    public UserPrincipal(User user) {
        this.userId = user.getId();
        this.organizationId = user.getOrganizationId();
        this.primaryBranchId = user.getPrimaryBranchId();
        this.fullName = user.getFullName();
        this.email = user.getEmail();
        this.passwordHash = user.getPasswordHash();
        this.preferredLanguage = user.getPreferredLanguage();
        this.active = user.isActive();
        this.roleCodes = user.getRoles().stream().map(Role::getCode).collect(Collectors.toUnmodifiableSet());
        this.permissionCodes = user.getRoles().stream()
                .flatMap(r -> r.getPermissions().stream())
                .map(Permission::getCode)
                .collect(Collectors.toUnmodifiableSet());
        this.branchIds = Set.copyOf(user.getBranchIds());

        Set<GrantedAuthority> auths = new HashSet<>();
        roleCodes.forEach(r -> auths.add(new SimpleGrantedAuthority("ROLE_" + r)));
        permissionCodes.forEach(p -> auths.add(new SimpleGrantedAuthority(p)));
        this.authorities = Collections.unmodifiableSet(auths);
    }

    public UUID getUserId() { return userId; }
    public UUID getOrganizationId() { return organizationId; }
    public UUID getPrimaryBranchId() { return primaryBranchId; }
    public String getFullName() { return fullName; }
    public String getEmail() { return email; }
    public String getPreferredLanguage() { return preferredLanguage; }
    public Set<String> getRoleCodes() { return roleCodes; }
    public Set<String> getPermissionCodes() { return permissionCodes; }
    public Set<UUID> getBranchIds() { return branchIds; }

    @Override public Collection<? extends GrantedAuthority> getAuthorities() { return authorities; }
    @Override public String getPassword() { return passwordHash; }
    @Override public String getUsername() { return email; }
    @Override public boolean isAccountNonExpired() { return true; }
    @Override public boolean isAccountNonLocked() { return true; }
    @Override public boolean isCredentialsNonExpired() { return true; }
    @Override public boolean isEnabled() { return active; }
}
