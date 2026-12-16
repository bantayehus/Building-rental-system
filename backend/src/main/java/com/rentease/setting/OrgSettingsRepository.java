package com.rentease.setting;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface OrgSettingsRepository extends JpaRepository<OrgSettings, UUID> {
    /** The tenant filter limits this to the current organization's single row. */
    Optional<OrgSettings> findFirstBy();
}
