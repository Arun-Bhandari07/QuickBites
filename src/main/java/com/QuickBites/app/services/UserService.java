package com.QuickBites.app.services;

import com.QuickBites.app.DTO.*;
import com.QuickBites.app.Exception.*;
import com.QuickBites.app.entities.User;
import com.QuickBites.app.enums.RoleName;
import com.QuickBites.app.mapper.UserMapper;
import com.QuickBites.app.repositories.UserRepository;
import com.QuickBites.app.repositories.UserRoleRepository;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class UserService {
    private final UserRepository users;
    private final UserRoleRepository roles;
    private final PasswordEncoder encoder;

    public UserService(UserRepository users, UserRoleRepository roles, PasswordEncoder encoder) {
        this.users = users;
        this.roles = roles;
        this.encoder = encoder;
    }

    @Transactional
    public UserProfileDTO registerCustomer(CustomerRegisterRequest request) {
        String email = normalizeEmail(request.getEmail());
        if (request.getPassword().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new BadRequestException("Password exceeds the BCrypt limit of 72 bytes.");
        }
        if (request.getUserName().equalsIgnoreCase("admin") || users.existsByUserNameOrEmail(request.getUserName(), email)) {
            throw new ResourceAlreadyExistsException("Username or email unavailable.");
        }
        var user = new User();
        user.setFirstName(request.getFirstName().strip());
        user.setLastName(request.getLastName().strip());
        user.setEmail(email);
        user.setUserName(request.getUserName());
        user.setPassword(encoder.encode(request.getPassword()));
        user.getRoles().add(roles.findByRole(RoleName.ROLE_CUSTOMER.name()).orElseThrow());
        return UserMapper.toDto(users.save(user));
    }

    private String normalizeEmail(String email) {
        if (email.equalsIgnoreCase("admin@quickbites.invalid")) throw new BadRequestException("Reserved address.");
        return email.toLowerCase(Locale.ROOT);
    }

    private User require(int id) {
        return users.findById(id).orElseThrow(() -> new ResourceNotFoundException("User not found."));
    }

    public Page<UserProfileDTO> list(Pageable page) { return users.findAll(page).map(UserMapper::toDto); }
    public UserProfileDTO get(int id) { return UserMapper.toDto(require(id)); }

    @Transactional
    public UserProfileDTO update(int id, UpdateProfileDTO request) {
        User user = require(id);
        user.setFirstName(request.firstName().strip());
        user.setLastName(request.lastName().strip());
        user.setEmail(normalizeEmail(request.email()));
        user.setPhone(request.phone());
        users.flush();
        return UserMapper.toDto(user);
    }

    @Transactional
    public UserProfileDTO assign(int id, Set<Integer> roleIds) {
        User user = require(id);
        protectAdmin(user);
        var selected = roles.findAllById(roleIds);
        if (selected.size() != roleIds.size()) throw new ResourceNotFoundException("Unknown role.");
        user.getRoles().clear();
        user.getRoles().addAll(selected);
        return UserMapper.toDto(user);
    }

    @Transactional
    public void delete(int id) {
        User user = require(id);
        protectAdmin(user);
        users.delete(user);
    }

    private void protectAdmin(User user) {
        if (user.getUserName().equals("admin")) throw new BadRequestException("Cannot remove the bootstrap administrator.");
    }
}
