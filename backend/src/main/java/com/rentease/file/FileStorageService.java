package com.rentease.file;

import com.rentease.common.ApiException;
import com.rentease.security.AuthUser;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Set;
import java.util.UUID;

/** Stores uploads on the local disk under {storage}/{orgId}/; swap for S3 in production. */
@Service
public class FileStorageService {

    private static final Set<String> ALLOWED_TYPES = Set.of(
            "image/png", "image/jpeg", "image/jpg", "image/webp", "image/gif", "application/pdf");

    private final Path root;
    private final StoredFileRepository files;

    public FileStorageService(@Value("${app.storage.dir}") String dir, StoredFileRepository files) throws IOException {
        this.root = Path.of(dir).toAbsolutePath().normalize();
        Files.createDirectories(root);
        this.files = files;
    }

    @Transactional
    public StoredFile store(MultipartFile file, UUID orgId) {
        if (file == null || file.isEmpty()) throw ApiException.badRequest("FILE_REQUIRED", "Please attach a file");
        String type = file.getContentType() == null ? "" : file.getContentType().toLowerCase();
        if (!ALLOWED_TYPES.contains(type)) {
            throw ApiException.badRequest("FILE_TYPE_NOT_ALLOWED", "Only images (PNG, JPG, WEBP, GIF) and PDF files are allowed");
        }
        String original = file.getOriginalFilename() == null ? "file" : Path.of(file.getOriginalFilename()).getFileName().toString();
        String folder = orgId == null ? "platform" : orgId.toString();
        String safeName = UUID.randomUUID() + "-" + original.replaceAll("[^A-Za-z0-9._-]", "_");
        Path target = root.resolve(folder).resolve(safeName).normalize();
        if (!target.startsWith(root)) throw ApiException.badRequest("BAD_FILE_NAME", "Invalid file name");
        try (InputStream in = file.getInputStream()) {
            Files.createDirectories(target.getParent());
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new IllegalStateException("Could not save the file", e);
        }
        StoredFile sf = new StoredFile();
        sf.setOrgId(orgId);
        sf.setOriginalName(original);
        sf.setContentType(type);
        sf.setSizeBytes(file.getSize());
        sf.setStoragePath(root.relativize(target).toString());
        return files.save(sf);
    }

    /** Returns the file if the user may read it: own organization, or the super admin. */
    @Transactional(readOnly = true)
    public StoredFile getForUser(UUID id, AuthUser user) {
        StoredFile sf = files.findById(id).orElseThrow(() -> ApiException.notFound("File"));
        boolean allowed = user.isSuperAdmin() || (sf.getOrgId() != null && sf.getOrgId().equals(user.orgId()));
        if (!allowed) throw ApiException.notFound("File");
        return sf;
    }

    public Resource load(StoredFile sf) {
        Path p = root.resolve(sf.getStoragePath()).normalize();
        if (!p.startsWith(root) || !Files.exists(p)) throw ApiException.notFound("File");
        return new FileSystemResource(p);
    }
}
