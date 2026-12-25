package com.rentease.alert;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OwnerAlertRepository extends JpaRepository<OwnerAlert, UUID> {

    Optional<OwnerAlert> findByDedupeKey(String dedupeKey);

    @EntityGraph(attributePaths = {"renter", "lease", "lease.unit", "lease.unit.building", "lease.unit.floor", "invoice"})
    List<OwnerAlert> findByStatusIn(Collection<OwnerAlert.Status> statuses);

    @EntityGraph(attributePaths = {"renter", "lease", "lease.unit", "lease.unit.building", "lease.unit.floor", "invoice"})
    @Query("select a from OwnerAlert a where a.status in :statuses and (:type is null or a.type = :type)")
    Page<OwnerAlert> search(@Param("statuses") Collection<OwnerAlert.Status> statuses,
                            @Param("type") OwnerAlert.Type type, Pageable pageable);

    long countByStatusIn(Collection<OwnerAlert.Status> statuses);
}
