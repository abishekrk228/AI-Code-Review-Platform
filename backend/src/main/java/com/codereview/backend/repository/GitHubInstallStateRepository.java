package com.codereview.backend.repository;

import com.codereview.backend.entity.GitHubInstallState;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface GitHubInstallStateRepository extends JpaRepository<GitHubInstallState, Long> {

    Optional<GitHubInstallState> findByStateHashAndUserIdAndUsedAtIsNullAndExpiresAtAfter(
        String stateHash,
        Long userId,
        Instant now
    );

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
        UPDATE GitHubInstallState s
        SET s.usedAt = :now
        WHERE s.stateHash = :stateHash
          AND s.user.id = :userId
          AND s.usedAt IS NULL
          AND s.expiresAt > :now
    """)
    int markStateUsedIfValid(
        @Param("stateHash") String stateHash,
        @Param("userId") Long userId,
        @Param("now") Instant now
    );

    void deleteByExpiresAtBefore(Instant cutoff);
}
