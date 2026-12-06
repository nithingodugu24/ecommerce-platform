package com.nithingodugu.ecommerce.authservice.service.impl;

import com.nithingodugu.ecommerce.authservice.domain.entity.RefreshToken;
import com.nithingodugu.ecommerce.authservice.domain.entity.User;
import com.nithingodugu.ecommerce.authservice.domain.enums.UserRole;
import com.nithingodugu.ecommerce.authservice.domain.enums.UserStatus;
import com.nithingodugu.ecommerce.authservice.dto.AuthTokens;
import com.nithingodugu.ecommerce.authservice.dto.LoginRequest;
import com.nithingodugu.ecommerce.authservice.dto.RegisterRequest;
import com.nithingodugu.ecommerce.authservice.dto.RegisterResponse;
import com.nithingodugu.ecommerce.authservice.exceptions.EmailAlreadyExistsException;
import com.nithingodugu.ecommerce.authservice.repository.RefreshTokenRepository;
import com.nithingodugu.ecommerce.authservice.repository.UserRepository;
import com.nithingodugu.ecommerce.authservice.security.jwt.JwtUtil;
import com.nithingodugu.ecommerce.authservice.service.AuthService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

import static net.logstash.logback.argument.StructuredArguments.kv;

@Service
@Transactional
@RequiredArgsConstructor
@Slf4j
public class AuthServiceImpl implements AuthService {

    private static final String BAD_CREDENTIALS_MSG = "Invalid email or password";
    private static final String ACCOUNT_INACTIVE_MSG = "Your account is not active";
    private static final String INVALID_REFRESH_TOKEN_MSG = "Invalid refresh token";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final RefreshTokenRepository refreshTokenRepository;
    private final AuthenticationManager authenticationManager;

    @Override
    public RegisterResponse register(RegisterRequest request) {
        String email = normalizeEmail(request.email());
        log.info("Register attempt", kv("email", email));

        if (userRepository.existsByEmail(email)) {
            log.warn("Register failed",
                    kv("email", email),
                    kv("reason", "ACCOUNT_ALREADY_EXISTS")
            );
            throw new EmailAlreadyExistsException("Email already exists");
        }

        String hashPassword = passwordEncoder.encode(request.password());
        User user = new User(email, hashPassword, UserRole.USER);
        userRepository.save(user);

        log.info("Register success",
                kv("userId", user.getId()),
                kv("role", user.getRole())
        );

        return mapToResponse(user);
    }

    @Override
    public AuthTokens login(LoginRequest request) {
        String email = normalizeEmail(request.email());
        log.info("Login attempt", kv("email", email));

        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(email, request.password())
            );
        } catch (DisabledException ex) {
            log.warn("Login failed",
                    kv("email", email),
                    kv("reason", "ACCOUNT_INACTIVE")
            );
            throw new DisabledException(ACCOUNT_INACTIVE_MSG);
        } catch (AuthenticationException ex) {
            log.warn("Login failed",
                    kv("email", email),
                    kv("reason", "INVALID_CREDENTIALS")
            );
            throw new BadCredentialsException(BAD_CREDENTIALS_MSG);
        }

        User user = (User) authentication.getPrincipal();
        if (user.getStatus() != UserStatus.ACTIVE) {
            log.warn("Login failed",
                    kv("email", email),
                    kv("reason", "ACCOUNT_INACTIVE")
            );
            throw new DisabledException(ACCOUNT_INACTIVE_MSG);
        }

        log.info("Login success",
                kv("userId", user.getId()),
                kv("role", user.getRole())
        );

        return issueTokens(user);
    }

    @Override
    public AuthTokens refresh(String rawRefreshToken) {
        log.debug("Refresh request");

        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new BadCredentialsException(INVALID_REFRESH_TOKEN_MSG);
        }

        String[] tokenParts = rawRefreshToken.split("\\.");
        if (tokenParts.length != 2) {
            log.warn("Refresh failed", kv("reason", "INVALID_FORMAT"));
            throw new BadCredentialsException(INVALID_REFRESH_TOKEN_MSG);
        }

        String tokenId = tokenParts[0];
        String tokenSecret = tokenParts[1];

        RefreshToken storedToken = refreshTokenRepository
                .findByTokenIdForUpdate(tokenId)
                .orElseThrow(() -> {
                    log.warn("Refresh failed",
                            kv("tokenId", tokenId),
                            kv("reason", "TOKEN_NOT_FOUND"));
                    return new BadCredentialsException(INVALID_REFRESH_TOKEN_MSG);
                });

        if (storedToken.isRevoked()) {
            log.warn("Refresh failed",
                    kv("tokenId", tokenId),
                    kv("userId", storedToken.getUser().getId()),
                    kv("reason", "TOKEN_REVOKED"));
            throw new BadCredentialsException(INVALID_REFRESH_TOKEN_MSG);
        }

        if (storedToken.getExpiry().isBefore(Instant.now())) {
            log.warn("Refresh failed",
                    kv("tokenId", tokenId),
                    kv("reason", "TOKEN_EXPIRED"));
            throw new BadCredentialsException(INVALID_REFRESH_TOKEN_MSG);
        }

        if (!passwordEncoder.matches(tokenSecret, storedToken.getTokenHash())) {
            log.warn("Refresh failed",
                    kv("tokenId", tokenId),
                    kv("reason", "TOKEN_MISMATCH"));
            throw new BadCredentialsException(INVALID_REFRESH_TOKEN_MSG);
        }

        User user = storedToken.getUser();
        if (user.getStatus() != UserStatus.ACTIVE) {
            log.warn("Refresh failed",
                    kv("userId", user.getId()),
                    kv("reason", "ACCOUNT_INACTIVE"));
            throw new DisabledException(ACCOUNT_INACTIVE_MSG);
        }

        storedToken.revoke();
        refreshTokenRepository.save(storedToken);

        AuthTokens rotated = issueTokens(user);

        log.info("Refresh success",
                kv("userId", user.getId()),
                kv("oldTokenId", tokenId)
        );

        return rotated;
    }

    @Override
    public void logout(String refreshToken) {
        log.debug("Logout attempt");

        if (refreshToken == null || refreshToken.isBlank()) {
            return;
        }

        String[] tokenParts = refreshToken.split("\\.");
        if (tokenParts.length != 2) {
            log.warn("Logout failed", kv("reason", "INVALID_FORMAT"));
            throw new BadCredentialsException(INVALID_REFRESH_TOKEN_MSG);
        }

        String tokenId = tokenParts[0];
        RefreshToken token = refreshTokenRepository
                .findByTokenIdForUpdate(tokenId)
                .orElseThrow(() -> {
                    log.warn("Logout failed",
                            kv("tokenId", tokenId),
                            kv("reason", "TOKEN_NOT_FOUND"));
                    return new BadCredentialsException(INVALID_REFRESH_TOKEN_MSG);
                });

        if (!passwordEncoder.matches(tokenParts[1], token.getTokenHash())) {
            throw new BadCredentialsException(INVALID_REFRESH_TOKEN_MSG);
        }

        if (!token.isRevoked()) {
            token.revoke();
            refreshTokenRepository.save(token);
        }

        log.info("Logout success",
                kv("userId", token.getUser().getId()),
                kv("tokenId", tokenId));
    }

    private AuthTokens issueTokens(User user) {
        String accessToken = jwtUtil.generateAccessToken(user.getId(), user.getRole().name());

        String tokenId = UUID.randomUUID().toString();
        String tokenSecret = UUID.randomUUID().toString();
        String rawRefreshToken = tokenId + "." + tokenSecret;
        String hashedSecret = passwordEncoder.encode(tokenSecret);

        RefreshToken refreshToken = new RefreshToken(
                tokenId,
                hashedSecret,
                user,
                Instant.now().plusSeconds(jwtUtil.getRefreshExpiration())
        );
        refreshTokenRepository.save(refreshToken);

        log.info("Tokens issued", kv("userId", user.getId()));

        return new AuthTokens(
                user.getId(),
                user.getEmail(),
                user.getRole(),
                user.getStatus(),
                accessToken,
                jwtUtil.getAccessExpiration(),
                rawRefreshToken
        );
    }

    private String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private RegisterResponse mapToResponse(User user) {
        return new RegisterResponse(
                user.getId(),
                user.getEmail(),
                user.getRole(),
                user.getStatus(),
                user.getCreatedAt()
        );
    }
}
