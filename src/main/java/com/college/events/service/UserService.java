package com.college.events.service;

import com.college.events.dto.AdminCreateUserRequest;
import com.college.events.dto.PageResponse;
import com.college.events.dto.RegisterRequest;
import com.college.events.dto.UserResponse;
import com.college.events.entity.Role;
import com.college.events.entity.User;
import com.college.events.exception.ConflictException;
import com.college.events.exception.ResourceNotFoundException;
import com.college.events.repository.UserRepository;
import com.college.events.util.Paging;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
@Transactional
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    /** Public self-registration always creates a STUDENT. */
    public UserResponse registerStudent(RegisterRequest request) {
        return toResponse(create(request.fullName(), request.email(), request.password(), Role.STUDENT));
    }

    public UserResponse createByAdmin(AdminCreateUserRequest request) {
        return toResponse(create(request.fullName(), request.email(), request.password(), request.role()));
    }

    @Transactional(readOnly = true)
    public UserResponse get(Long id) {
        return userRepository.findById(id).map(this::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    @Transactional(readOnly = true)
    public PageResponse<UserResponse> list(int page, int size) {
        return PageResponse.of(userRepository
                .findAll(Paging.of(page, size, Sort.by("createdAt").descending()))
                .map(this::toResponse));
    }

    private User create(String fullName, String email, String rawPassword, Role role) {
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmail(normalized)) {
            throw new ConflictException("Email is already registered");
        }
        User user = new User();
        user.setFullName(fullName.trim());
        user.setEmail(normalized);
        user.setPassword(passwordEncoder.encode(rawPassword));
        user.setRole(role);
        return userRepository.save(user);
    }

    private UserResponse toResponse(User u) {
        return new UserResponse(u.getId(), u.getFullName(), u.getEmail(), u.getRole(), u.isEnabled(), u.getCreatedAt());
    }
}
