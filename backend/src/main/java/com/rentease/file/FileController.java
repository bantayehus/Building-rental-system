package com.rentease.file;

import com.rentease.security.CurrentUser;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/files")
public class FileController {

    private final FileStorageService storage;

    public FileController(FileStorageService storage) {
        this.storage = storage;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','ACCOUNTANT','MAINTENANCE')")
    public Map<String, Object> upload(@RequestPart("file") MultipartFile file) {
        StoredFile sf = storage.store(file, CurrentUser.orgId());
        return Map.of("id", sf.getId(), "name", sf.getOriginalName(), "contentType", sf.getContentType(), "size", sf.getSizeBytes());
    }

    @GetMapping("/{id}")
    public ResponseEntity<Resource> download(@PathVariable UUID id) {
        StoredFile sf = storage.getForUser(id, CurrentUser.get());
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(sf.getContentType() == null ? "application/octet-stream" : sf.getContentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().filename(sf.getOriginalName()).build().toString())
                .body(storage.load(sf));
    }
}
