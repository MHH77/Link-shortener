package org.mhh.repository;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.mhh.domain.OwnerWorkspace;
import org.springframework.data.jpa.repository.*;

public interface WorkspaceRepository extends JpaRepository<OwnerWorkspace, Long> {
    java.util.List<OwnerWorkspace> findByOwnerIdOrderByIdDesc(java.util.UUID owner, org.springframework.data.domain.Pageable page);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<OwnerWorkspace> findByIdAndOwnerId(long id, java.util.UUID owner);

    Optional<OwnerWorkspace> findByKeyHash(String hash);
    Optional<OwnerWorkspace> findByAnalyticsKeyHash(String hash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select w from OwnerWorkspace w where w.keyHash = ?1")
    Optional<OwnerWorkspace> lockByKeyHash(String hash);
}
