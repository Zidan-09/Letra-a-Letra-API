package com.letraaletra.api.features.user.infrastructure.persistence.postgres.jpa;

import com.letraaletra.api.features.user.infrastructure.persistence.postgres.entity.UserJpaEntity;
import com.letraaletra.api.features.user.infrastructure.persistence.postgres.projection.UserProjection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;
import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SpringDataUserRepository
        extends JpaRepository<UserJpaEntity, UUID> {

    String FIND_DETAILS = """
    SELECT
        u.id AS userId,
        u.username AS username,
        u.email AS email,
        u.passwordHash AS passwordHash,
        u.googleId AS googleId,
        u.tokenVersion as tokenVersion,

        u.currentGameId AS currentGameId,
    
        b.type AS banType,
        b.reason AS banReason,
        b.expiresAt AS banExpiresAt,

        s.totalMatches AS totalMatches,
        s.totalWins AS totalWins,
        s.winStreak AS winStreak,
        s.level AS level,
        s.experience AS experience,
        s.rankingPoints AS rankingPoints,

        w.softCoins AS softCoins,
        w.hardGems AS hardGems,

        u.createdAt AS createdAt

    FROM UserJpaEntity u

    JOIN UserStatsJpaEntity s
        ON s.userId = u.id

    JOIN UserWalletJpaEntity w
        ON w.userId = u.id
    
    LEFT JOIN BanHistoryJpaEntity b
        ON b.userId = u.id
       AND b.removedAt IS NULL
       AND (b.expiresAt IS NULL OR b.expiresAt > CURRENT_TIMESTAMP)
    """;

    boolean existsByUsername(String username);

    boolean existsByEmail(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM UserJpaEntity u WHERE u.id = :id")
    Optional<UserJpaEntity> findByIdForUpdate(@Param("id") UUID id);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Transactional
    @Query("UPDATE UserJpaEntity u SET u.email = :email, u.passwordHash = :passwordHash "
            + "WHERE u.id = :userId AND u.email IS NULL "
            + "AND u.passwordHash IS NULL AND u.googleId IS NULL")
    int linkEmailPassword(@Param("userId") UUID userId, @Param("email") String email,
            @Param("passwordHash") String passwordHash);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Transactional
    @Query("UPDATE UserJpaEntity u SET u.email = :email, u.googleId = :googleId "
            + "WHERE u.id = :userId AND u.email IS NULL "
            + "AND u.passwordHash IS NULL AND u.googleId IS NULL")
    int linkGoogle(@Param("userId") UUID userId, @Param("email") String email,
            @Param("googleId") String googleId);

    @Query(FIND_DETAILS + " WHERE u.id = :id")
    Optional<UserProjection> findDetailsById(UUID id);

    @Query(FIND_DETAILS + " WHERE u.id IN :ids")
    List<UserProjection> findDetailsByIds(List<UUID> ids);

    @Query(FIND_DETAILS + " WHERE u.username = :username")
    Optional<UserProjection> findDetailsByUsername(String username);

    @Query(FIND_DETAILS + " WHERE u.email = :email")
    Optional<UserProjection> findDetailsByEmail(String email);

    @Query(FIND_DETAILS + " WHERE u.googleId = :googleId")
    Optional<UserProjection> findDetailsByGoogleId(String googleId);

    @Query(FIND_DETAILS)
    Page<UserProjection> findDetails(Pageable pageable);

    @Query(FIND_DETAILS + """
             WHERE LOWER(u.username) LIKE LOWER(CONCAT('%', :search, '%'))
             ORDER BY
             CASE
                 WHEN LOWER(u.username) LIKE LOWER(CONCAT(:search, '%')) THEN 0
                 ELSE 1
             END,
             u.username
            """)
    Page<UserProjection> search(String search, Pageable pageable);
}
