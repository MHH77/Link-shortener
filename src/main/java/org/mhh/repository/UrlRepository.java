package org.mhh.repository;

import org.mhh.domain.Url;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface UrlRepository extends JpaRepository<Url, Long> {
    org.springframework.data.domain.Page<Url> findByOwnerIdOrderByIdDesc(java.util.UUID owner, org.springframework.data.domain.Pageable page);
    Optional<Url> findByOwnerIdAndShortCode(java.util.UUID owner, String code);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    Optional<Url> findForUpdateByOwnerIdAndShortCode(java.util.UUID owner, String code);

    interface WorkspaceLink {
        Long getId();
        String getShortCode();
        String getOriginalUrl();
    }

    java.util.List<WorkspaceLink> findByWorkspaceIdAndIdLessThanOrderByIdDesc(
            long workspaceId, long beforeId, org.springframework.data.domain.Pageable page);
    long countByModerationState(org.mhh.domain.ModerationState state);
    @Modifying
    @Query(value = "insert into reserved_alias(short_code) values (?1)", nativeQuery = true)
    void reserveAlias(String code);

    @Modifying
    @Query("update Url link set link.clickCount = link.clickCount + 1 where link.id = ?1")
    int incrementClickCount(Long id);

    Optional<Url> findByShortCode(String shortCode);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    Optional<Url> findByWorkspaceIdAndShortCode(long workspaceId, String code);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select link from Url link where link.shortCode = ?1")
    Optional<Url> lockByShortCode(String code);

    @Query("select link.shortCode from Url link where link.moderationState = org.mhh.domain.ModerationState.REPORTED order by link.id")
    java.util.List<String> reportedCodes(org.springframework.data.domain.Pageable page);
    boolean existsByShortCode(String shortCode);
    Optional<Url> findByOwnerIdIsNullAndOriginalUrl(String originalUrl);
}
