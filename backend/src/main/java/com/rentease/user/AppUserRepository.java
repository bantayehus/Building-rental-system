package com.rentease.user;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AppUserRepository extends JpaRepository<AppUser, UUID> {
    Optional<AppUser> findByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCase(String email);
    Optional<AppUser> findByPhone(String phone);
    boolean existsByPhone(String phone);
    boolean existsByPhoneAndIdNot(String phone, UUID id);
    boolean existsByRole(Role role);
    List<AppUser> findByOrgIdOrderByFullNameAsc(UUID orgId);
    Optional<AppUser> findByIdAndOrgId(UUID id, UUID orgId);
    Optional<AppUser> findByOrgIdAndRenterId(UUID orgId, UUID renterId);
    long countByOrgIdAndRoleNotAndActiveTrue(UUID orgId, Role role);
    Optional<AppUser> findFirstByOrgIdAndRoleOrderByCreatedAtAsc(UUID orgId, Role role);
}
