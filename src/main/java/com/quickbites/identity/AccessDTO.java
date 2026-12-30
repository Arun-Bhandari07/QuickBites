package com.quickbites.identity;


import java.util.Set;
import jakarta.validation.constraints.*;

public final class AccessDTO {
    private AccessDTO() {}

    public record RoleRequest(@NotBlank @Pattern(regexp="ROLE_[A-Z][A-Z0-9_]{0,58}") String name,
                              @Size(max=255) String description, @NotNull Set<@NotNull @Positive Integer> permissionIds) {}
    public record RoleResponse(int id, String name, String description, Set<Integer> permissionIds) {}
    public record PermissionRequest(@NotBlank @Pattern(regexp="(?!ROLE_)[A-Z][A-Z0-9_]{0,63}") String name,
                                    @Size(max=255) String description) {}
    public record PermissionResponse(int id, String name, String description) {}
}
