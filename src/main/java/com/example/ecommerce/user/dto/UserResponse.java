package com.example.ecommerce.user.dto;

import com.example.ecommerce.user.model.Role;
import com.example.ecommerce.user.model.User;

public record UserResponse(
        Long id,
        String username,
        String email,
        Role role,
        Long warehouseId
) {
    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getUsername(), user.getEmail(), user.getRole(), user.getWarehouseId());
    }
}
