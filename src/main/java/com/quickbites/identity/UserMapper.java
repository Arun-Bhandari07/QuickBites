package com.quickbites.identity;


import java.util.stream.Collectors;

public class UserMapper {
    public static UserProfileDTO toDto(User user) {
        return new UserProfileDTO(user.getId(), user.getUserName(), user.getFirstName(), user.getLastName(),
                user.getEmail(), user.getPhone(), user.getRoles().stream().map(UserRole::getRole).collect(Collectors.toSet()),
                user.getCreatedAt(), user.getUpdatedAt());
    }
}
