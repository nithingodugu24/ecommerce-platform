package com.nithingodugu.ecommerce.authservice.repository;

import com.nithingodugu.ecommerce.authservice.domain.entity.RefreshToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, String> {

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    Optional<RefreshToken> findByTokenIdAndRevokedFalse(String tokenId);
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("update RefreshToken t set t.revoked=true where t.user.id=:userId")
    void revokeForUser(java.util.UUID userId);
}
