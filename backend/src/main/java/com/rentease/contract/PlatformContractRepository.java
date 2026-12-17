package com.rentease.contract;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PlatformContractRepository extends JpaRepository<PlatformContract, UUID> {

    List<PlatformContract> findByOrganizationIdOrderByCreatedAtDesc(UUID orgId);

    Optional<PlatformContract> findFirstByOrganizationIdOrderByCreatedAtDesc(UUID orgId);

    Optional<PlatformContract> findFirstByOrganizationIdAndStatusOrderByCreatedAtDesc(UUID orgId, ContractStatus status);

    @Query(value = "select nextval('platform_contract_number_seq')", nativeQuery = true)
    long nextNumber();
}
