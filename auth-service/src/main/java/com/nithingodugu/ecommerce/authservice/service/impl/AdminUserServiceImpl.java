package com.nithingodugu.ecommerce.authservice.service.impl;

import com.nithingodugu.ecommerce.authservice.Util.Mappers;
import com.nithingodugu.ecommerce.authservice.domain.entity.User;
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

import java.util.UUID;

import static net.logstash.logback.argument.StructuredArguments.kv;

@Service
@RequiredArgsConstructor
@Slf4j
public class AdminUserServiceImpl implements AdminUserService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final Mappers mappers;

    @Override
    @Transactional(readOnly = true)
    public Page<UserProfileResponse> getAllUsers(Pageable pageable) {
        log.info("Admin action",
                kv("action", "GET_USERS"),
                kv("page", pageable.getPageNumber()),
                kv("size", pageable.getPageSize())
        );

        return userRepository.findAll(pageable)
                .map(mappers::mapUserToUserProfileResponse);
    }

    @Override
    @Transactional
    public UserProfileResponse updateUserStatus(UUID userId, UserStatus status) {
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
}
