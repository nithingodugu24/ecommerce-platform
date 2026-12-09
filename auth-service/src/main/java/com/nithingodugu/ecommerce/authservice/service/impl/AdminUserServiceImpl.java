package com.nithingodugu.ecommerce.authservice.service.impl;

import com.nithingodugu.ecommerce.authservice.Util.Mappers;
import com.nithingodugu.ecommerce.authservice.domain.entity.User;
import com.nithingodugu.ecommerce.authservice.domain.enums.UserRole;
import com.nithingodugu.ecommerce.authservice.domain.enums.UserStatus;
import com.nithingodugu.ecommerce.authservice.dto.UserProfileResponse;
import com.nithingodugu.ecommerce.authservice.exceptions.UserNotFoundException;
import com.nithingodugu.ecommerce.authservice.repository.RefreshTokenRepository;
import com.nithingodugu.ecommerce.authservice.repository.UserRepository;
import com.nithingodugu.ecommerce.authservice.service.AdminUserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import static net.logstash.logback.argument.StructuredArguments.kv;

@Service
@RequiredArgsConstructor
@Slf4j
public class AdminUserServiceImpl implements AdminUserService {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of("id", "email", "role", "status", "createdAt");

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final Mappers mappers;

    @Override
    @Transactional(readOnly = true)
    public Page<UserProfileResponse> getAllUsers(Pageable pageable) {
        return getAllUsers(null, null, null, pageable);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<UserProfileResponse> getAllUsers(String search, UserRole role, UserStatus status, Pageable pageable) {
        validateSort(pageable);
        log.info("Admin action",
                kv("action", "GET_USERS"),
                kv("page", pageable.getPageNumber()),
                kv("size", pageable.getPageSize())
        );

        String pattern = buildLikePattern(search);
        return userRepository.findAdminUsers(pattern, role, status, pageable)
                .map(mappers::mapUserToUserProfileResponse);
    }

    @Override
    @Transactional
    public UserProfileResponse updateUserStatus(UUID userId, UserStatus status) {
        return updateUserStatus(userId, status, null);
    }

    @Override
    @Transactional
    public UserProfileResponse updateUserStatus(UUID userId, UserStatus status, UUID actingAdminId) {
        if (actingAdminId != null && actingAdminId.equals(userId) && status == UserStatus.DISABLED) {
            throw new IllegalArgumentException("You cannot disable your own administrator account");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFoundException("User not found"));

        if (status == UserStatus.DISABLED) {
            user.disable();
            refreshTokenRepository.revokeForUser(userId);
        } else {
            user.enable();
        }
        userRepository.save(user);

        log.info("Admin updated user status",
                kv("targetUserId", userId),
                kv("status", status)
        );

        return mappers.mapUserToUserProfileResponse(user);
    }

    @Override
    @Transactional
    public UserProfileResponse updateUserRole(UUID userId, UserRole role, UUID actingAdminId) {
        if (actingAdminId != null && actingAdminId.equals(userId) && role != UserRole.ADMIN) {
            throw new IllegalArgumentException("You cannot remove ADMIN role from your own account");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFoundException("User not found"));

        if (user.getRole() != role) {
            user.changeRole(role);
            userRepository.save(user);
            refreshTokenRepository.revokeForUser(userId);
        }

        log.info("Admin updated user role",
                kv("targetUserId", userId),
                kv("role", role)
        );

        return mappers.mapUserToUserProfileResponse(user);
    }

    private void validateSort(Pageable pageable) {
        pageable.getSort().forEach(order -> {
            if (!ALLOWED_SORT_FIELDS.contains(order.getProperty())) {
                throw new IllegalArgumentException("Unsupported sort field: " + order.getProperty());
            }
        });
    }

    private String buildLikePattern(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String escaped = raw.trim()
                .toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
