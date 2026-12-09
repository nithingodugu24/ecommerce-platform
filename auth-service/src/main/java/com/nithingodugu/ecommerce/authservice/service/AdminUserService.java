package com.nithingodugu.ecommerce.authservice.service;

import com.nithingodugu.ecommerce.authservice.domain.enums.UserRole;
import com.nithingodugu.ecommerce.authservice.domain.enums.UserStatus;
import com.nithingodugu.ecommerce.authservice.dto.UserProfileResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

public interface AdminUserService {

    Page<UserProfileResponse> getAllUsers(Pageable pageable);

    Page<UserProfileResponse> getAllUsers(String search, UserRole role, UserStatus status, Pageable pageable);

    UserProfileResponse updateUserStatus(UUID userId, UserStatus status);

    UserProfileResponse updateUserStatus(UUID userId, UserStatus status, UUID actingAdminId);

    UserProfileResponse updateUserRole(UUID userId, UserRole role, UUID actingAdminId);
}
