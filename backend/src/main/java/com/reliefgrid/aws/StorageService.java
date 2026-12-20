package com.reliefgrid.aws;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.Set;
import java.util.UUID;

@Service
public class StorageService {
    private static final Logger log = LoggerFactory.getLogger(StorageService.class);
    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
        "image/jpeg", "image/png", "image/webp", "application/pdf", "text/plain", "text/csv"
    );

    private final AwsProperties props;
    private final S3Client s3Client;
    private final S3Presigner s3Presigner;
    private final Path localRoot;

    public record StoredFile(String storageKey, String provider, String safeFileName, String contentType, long sizeBytes) {}

    public StorageService(
        AwsProperties props,
        ObjectProvider<S3Client> s3ClientProvider,
        ObjectProvider<S3Presigner> s3PresignerProvider,
        @Value("${reliefgrid.storage.local-dir:./data/uploads}") String localDir
    ) {
        this.props = props;
        this.s3Client = s3ClientProvider.getIfAvailable();
        this.s3Presigner = s3PresignerProvider.getIfAvailable();
        this.localRoot = Path.of(localDir).toAbsolutePath().normalize();
    }

    public StoredFile store(MultipartFile file, String folder) {
        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "File cannot be empty");
        }
        String contentType = file.getContentType() == null ? "application/octet-stream" : file.getContentType().toLowerCase();
        if (!ALLOWED_CONTENT_TYPES.contains(contentType)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Unsupported file type. Allowed: JPEG, PNG, WEBP, PDF, TXT, CSV");
        }
        String original = file.getOriginalFilename() == null ? "evidence" : Path.of(file.getOriginalFilename()).getFileName().toString();
        String safeName = original.replaceAll("[^a-zA-Z0-9._-]", "_");
        String key = folder + "/" + UUID.randomUUID() + "-" + safeName;

        if (isS3Active()) {
            try {
                PutObjectRequest put = PutObjectRequest.builder()
                    .bucket(props.getS3().getBucket())
                    .key(key)
                    .contentType(contentType)
                    .build();
                s3Client.putObject(put, RequestBody.fromInputStream(file.getInputStream(), file.getSize()));
                log.info("Uploaded attachment to S3 key={}", key);
                return new StoredFile(key, "S3", safeName, contentType, file.getSize());
            } catch (Exception ex) {
                log.error("Failed to upload attachment to S3: {}", ex.getMessage());
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Failed to upload file to S3");
            }
        }

        // Local filesystem fallback when AWS_ENABLED=false
        try {
            Path target = localRoot.resolve(key).normalize();
            if (!target.startsWith(localRoot)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid storage path");
            }
            Files.createDirectories(target.getParent());
            Files.copy(file.getInputStream(), target, StandardCopyOption.REPLACE_EXISTING);
            log.info("Stored attachment locally at {}", target);
            return new StoredFile(key, "LOCAL", safeName, contentType, file.getSize());
        } catch (IOException ex) {
            log.error("Failed to store attachment locally: {}", ex.getMessage());
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to store file");
        }
    }

    public String createDownloadUrl(String storageKey, String provider, Long attachmentId) {
        if ("S3".equals(provider) && isS3Active()) {
            GetObjectRequest getReq = GetObjectRequest.builder()
                .bucket(props.getS3().getBucket())
                .key(storageKey)
                .build();
            GetObjectPresignRequest presignReq = GetObjectPresignRequest.builder()
                .signatureDuration(Duration.ofMinutes(Math.max(1, props.getS3().getPresignMinutes())))
                .getObjectRequest(getReq)
                .build();
            return s3Presigner.presignGetObject(presignReq).url().toString();
        }
        return "/api/attachments/" + attachmentId + "/download";
    }

    public byte[] readLocalBytes(String storageKey) {
        Path target = localRoot.resolve(storageKey).normalize();
        if (!target.startsWith(localRoot) || !Files.exists(target)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Attachment file not found");
        }
        try {
            return Files.readAllBytes(target);
        } catch (IOException ex) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Unable to read attachment");
        }
    }

    public boolean isS3Active() {
        return props.isEnabled() && s3Client != null && s3Presigner != null
            && props.getS3().getBucket() != null && !props.getS3().getBucket().isBlank();
    }
}
