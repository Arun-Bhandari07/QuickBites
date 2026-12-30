package com.quickbites.identity;
import com.quickbites.shared.BaseEntity;

import java.util.HashSet;
import java.util.Set;
import jakarta.persistence.*;

@Entity
public class UserRole extends BaseEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private int id;
    private String role;
    private String description;

    @ManyToMany
    @org.hibernate.annotations.BatchSize(size=50)
    @JoinTable(name = "role_permissions", joinColumns = @JoinColumn(name = "role_id"),
            inverseJoinColumns = @JoinColumn(name = "permission_id"))
    private Set<Permission> permissions = new HashSet<>();

    public int getId() { return id; }
    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public Set<Permission> getPermissions() { return permissions; }
}
