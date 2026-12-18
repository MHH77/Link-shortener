package org.mhh.repository;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.mhh.domain.OwnerWorkspace;
import org.springframework.data.jpa.repository.*;

public interface WorkspaceRepository extends JpaRepository<OwnerWorkspace, Long> {
    Optional<OwnerWorkspace> findByKeyHash(String hash);
    Optional<OwnerWorkspace> findByAnalyticsKeyHash(String hash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select w from OwnerWorkspace w where w.keyHash = ?1")
    Optional<OwnerWorkspace> lockByKeyHash(String hash);
}
