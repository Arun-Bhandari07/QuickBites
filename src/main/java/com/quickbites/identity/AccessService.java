package com.quickbites.identity;
import com.quickbites.identity.AccessDTO.*;
import com.quickbites.shared.BadRequestException;
import com.quickbites.shared.ResourceNotFoundException;

import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
@PreAuthorize("hasRole('ADMIN')")
public class AccessService {
    private final UserRoleRepository roles;
    private final PermissionRepository permissions;

    private final com.quickbites.shared.AuditTrail audit;
    public AccessService(UserRoleRepository roles, PermissionRepository permissions, com.quickbites.shared.AuditTrail audit) {
        this.audit = audit;
        this.roles = roles;
        this.permissions = permissions;
    }

    private UserRole role(int id) {
        return roles.findById(id).orElseThrow(() -> new ResourceNotFoundException("Role not found."));
    }

    private Permission permission(int id) {
        return permissions.findById(id).orElseThrow(() -> new ResourceNotFoundException("Permission not found."));
    }

    private RoleResponse view(UserRole role) {
        return new RoleResponse(role.getId(), role.getRole(), role.getDescription(),
                role.getPermissions().stream().map(Permission::getId).collect(Collectors.toSet()));
    }

    private PermissionResponse view(Permission p) { return new PermissionResponse(p.getId(), p.getName(), p.getDescription()); }
    public RoleResponse getRole(int id) { return view(role(id)); }
    public PermissionResponse getPermission(int id) { return view(permission(id)); }
    public Page<RoleResponse> roles(Pageable page) { return roles.findAll(page).map(this::view); }
    public Page<PermissionResponse> permissions(Pageable page) { return permissions.findAll(page).map(this::view); }

    @Transactional
    public RoleResponse saveRole(Integer id, RoleRequest request) {
        UserRole role = id == null ? new UserRole() : role(id);
        if (RoleName.isBuiltIn(role.getRole()) && !request.name().equals(role.getRole())) {
            throw new BadRequestException("Cannot rename a built-in role.");
        }
        var grants = permissions.findAllById(request.permissionIds());
        if (grants.size() != request.permissionIds().size()) throw new ResourceNotFoundException("Unknown permission.");
        role.setRole(request.name());
        role.setDescription(request.description());
        role.getPermissions().clear();
        role.getPermissions().addAll(grants);
        var result = roles.save(role);
        audit.record("ROLE_SAVED", "role:" + result.getId());
        return view(result);
    }

    @Transactional
    public void deleteRole(int id) {
        var role = role(id);
        if (RoleName.isBuiltIn(role.getRole())) throw new BadRequestException("Cannot delete a built-in role.");
        roles.delete(role);
        audit.record("ROLE_DELETED", "role:" + id);
    }

    @Transactional
    public PermissionResponse savePermission(Integer id, PermissionRequest request) {
        Permission p = id == null ? new Permission() : permission(id);
        if (p.isBuiltIn() && !p.getName().equals(request.name())) {
            throw new BadRequestException("Cannot rename a built-in permission.");
        }
        p.setName(request.name());
        p.setDescription(request.description());
        var result = permissions.save(p);
        audit.record("PERMISSION_SAVED", "permission:" + result.getId());
        return view(result);
    }

    @Transactional
    public void deletePermission(int id) {
        var p = permission(id);
        if (p.isBuiltIn()) throw new BadRequestException("Cannot delete a built-in permission.");
        permissions.delete(p);
        audit.record("PERMISSION_DELETED", "permission:" + id);
    }
}
