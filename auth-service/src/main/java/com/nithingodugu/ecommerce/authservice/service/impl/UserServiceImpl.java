package com.nithingodugu.ecommerce.authservice.service.impl;

import com.nithingodugu.ecommerce.authservice.Util.Mappers;
import com.nithingodugu.ecommerce.authservice.domain.entity.User;
import com.nithingodugu.ecommerce.authservice.domain.enums.UserStatus;
import com.nithingodugu.ecommerce.authservice.dto.ChangePasswordRequest;
import com.nithingodugu.ecommerce.authservice.dto.UserProfileResponse;
import com.nithingodugu.ecommerce.authservice.exceptions.UserNotFoundException;
import com.nithingodugu.ecommerce.authservice.repository.RefreshTokenRepository;
import com.nithingodugu.ecommerce.authservice.repository.UserRepository;
import com.nithingodugu.ecommerce.authservice.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static net.logstash.logback.argument.StructuredArguments.kv;

@Service
@Transactional
@RequiredArgsConstructor
@Slf4j
public class UserServiceImpl implements UserService {

    private final Mappers mappers;
    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(UUID userId) {
        log.debug("Get profile attempt", kv("userId", userId));

        User user = userRepository.findById(userId)
                .orElseThrow(() -> {
                    log.warn("Get profile failed", kv("userId", userId), kv("reason", "USER_NOT_FOUND"));
                    return new UserNotFoundException("User not found");
                });

        return mappers.mapUserToUserProfileResponse(user);
    }

    @Override
    public void changePassword(UUID userId, ChangePasswordRequest request) {
        log.info("Change password attempt", kv("userId", userId));

        User user = userRepository.findById(userId)
                .orElseThrow(() -> {
                    log.warn("Change password failed", kv("userId", userId), kv("reason", "USER_NOT_FOUND"));
                    return new UserNotFoundException("User not found");
                });

        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new DisabledException("Your account is not active");
        }

        if (!passwordEncoder.matches(request.oldPassword(), user.getPassword())) {
            log.warn("Change password failed", kv("userId", userId), kv("reason", "PASSWORD_MISMATCH"));
            throw new BadCredentialsException("Current password is incorrect");
        }

        if (passwordEncoder.matches(request.newPassword(), user.getPassword())) {
            throw new IllegalArgumentException("New password must be different from the current password");
        }

        user.changePassword(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
        refreshTokens.revokeForUser(userId);

        log.info("Change password success", kv("userId", userId));
    }
}
