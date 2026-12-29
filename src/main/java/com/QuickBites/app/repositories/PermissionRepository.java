package com.QuickBites.app.repositories;

import com.QuickBites.app.entities.Permission;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PermissionRepository extends JpaRepository<Permission, Integer> {}
