package com.example.ecommerce.user.service;

import com.example.ecommerce.user.model.Role;
import com.example.ecommerce.user.model.User;
import com.example.ecommerce.user.repo.UserRepository;

import com.example.ecommerce.common.exception.ConflictException;
import com.example.ecommerce.user.dto.AdminCreateUserRequest;
import com.example.ecommerce.user.dto.RegisterRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public User registerCustomer(RegisterRequest request) {
        return createUser(request.username(), request.email(), request.password(), Role.CUSTOMER, null);
    }

    @Transactional
    public User createUser(AdminCreateUserRequest request) {
        if (request.role() == Role.WAREHOUSE_STAFF && request.warehouseId() == null) {
            throw new ConflictException("warehouseId is required when creating a WAREHOUSE_STAFF user");
        }
        return createUser(request.username(), request.email(), request.password(), request.role(), request.warehouseId());
    }

    private User createUser(String username, String email, String rawPassword, Role role, Long warehouseId) {
        if (userRepository.existsByUsername(username)) {
            throw new ConflictException("Username already taken: " + username);
        }
        if (userRepository.existsByEmail(email)) {
            throw new ConflictException("Email already registered: " + email);
        }
        User user = User.builder()
                .username(username)
                .email(email)
                .passwordHash(passwordEncoder.encode(rawPassword))
                .role(role)
                .warehouseId(role == Role.WAREHOUSE_STAFF ? warehouseId : null)
                .enabled(true)
                .build();
        return userRepository.save(user);
    }
}
