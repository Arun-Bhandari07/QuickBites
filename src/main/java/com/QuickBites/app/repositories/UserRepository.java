package com.QuickBites.app.repositories;

import com.QuickBites.app.entities.User;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Integer> {
    @EntityGraph(attributePaths = {"roles", "roles.permissions"})
    Optional<User> findByUserName(String userName);
    boolean existsByUserNameOrEmail(String userName, String email);
}
