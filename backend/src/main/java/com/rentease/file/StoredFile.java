package com.rentease.file;

import com.rentease.common.BaseEntity;
import jakarta.persistence.*;

import java.util.UUID;

/** Metadata of an uploaded file. org_id is null for platform files. */
@Entity
@Table(name = "stored_file")
public class StoredFile extends BaseEntity {
    @Column(name = "org_id")
    private UUID orgId;
    @Column(name = "original_name", nullable = false)
    private String originalName;
    @Column(name = "content_type")
    private String contentType;
    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;
    @Column(name = "storage_path", nullable = false)
    private String storagePath;

    public UUID getOrgId() { return orgId; }
    public void setOrgId(UUID orgId) { this.orgId = orgId; }
    public String getOriginalName() { return originalName; }
    public void setOriginalName(String originalName) { this.originalName = originalName; }
    public String getContentType() { return contentType; }
    public void setContentType(String contentType) { this.contentType = contentType; }
    public long getSizeBytes() { return sizeBytes; }
    public void setSizeBytes(long sizeBytes) { this.sizeBytes = sizeBytes; }
    public String getStoragePath() { return storagePath; }
    public void setStoragePath(String storagePath) { this.storagePath = storagePath; }
}
