package com.rentease.setting;

import jakarta.persistence.*;

import java.time.Instant;

/** A key/value setting the system owner can change at runtime. */
@Entity
@Table(name = "platform_setting")
public class PlatformSetting {
    @Id
    @Column(name = "setting_key")
    private String key;
    @Column(name = "setting_value")
    private String value;
    private String description;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    protected PlatformSetting() {}

    public PlatformSetting(String key, String value, String description) {
        this.key = key;
        this.value = value;
        this.description = description;
    }

    @PreUpdate
    @PrePersist
    void touch() { updatedAt = Instant.now(); }

    public String getKey() { return key; }
    public String getValue() { return value; }
    public void setValue(String value) { this.value = value; }
    public String getDescription() { return description; }
    public Instant getUpdatedAt() { return updatedAt; }
}
