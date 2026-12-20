package com.reliefgrid.service;

import com.reliefgrid.aws.StorageService;
import com.reliefgrid.model.Attachment;
import com.reliefgrid.model.Enums;
import com.reliefgrid.repository.AttachmentRepository;
import com.reliefgrid.repository.EmergencyRepository;
import com.reliefgrid.repository.ShipmentRepository;
import com.reliefgrid.security.CurrentUserService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

@Service
public class AttachmentService {
    private final AttachmentRepository repo;
    private final EmergencyRepository emergencies;
    private final ShipmentRepository shipments;
    private final StorageService storage;
    private final CurrentUserService currentUser;
    private final AuditService auditService;

    public record AttachmentView(
        Long id,
        Enums.AttachmentEntityType entityType,
        Long entityId,
        String fileName,
        String contentType,
        long sizeBytes,
        String storageProvider,
        String downloadUrl,
        String uploadedBy,
        Instant createdAt
    ) {}

    public AttachmentService(
        AttachmentRepository repo,
        EmergencyRepository emergencies,
        ShipmentRepository shipments,
        StorageService storage,
        CurrentUserService currentUser,
        AuditService auditService
    ) {
        this.repo = repo;
        this.emergencies = emergencies;
        this.shipments = shipments;
        this.storage = storage;
        this.currentUser = currentUser;
        this.auditService = auditService;
    }

    @Transactional
    public AttachmentView upload(Enums.AttachmentEntityType entityType, Long entityId, MultipartFile file) {
        verifyEntityExists(entityType, entityId);
        String folder = entityType.name().toLowerCase() + "/" + entityId;
        StorageService.StoredFile stored = storage.store(file, folder);

        Attachment a = new Attachment();
        a.setEntityType(entityType);
        a.setEntityId(entityId);
        a.setFileName(stored.safeFileName());
        a.setContentType(stored.contentType());
        a.setSizeBytes(stored.sizeBytes());
        a.setStorageKey(stored.storageKey());
        a.setStorageProvider(stored.provider());
        a.setUploadedBy(currentUser.getOptional().orElse(null));
        Attachment saved = repo.save(a);

        auditService.record("ATTACHMENT_UPLOADED", entityType.name(), entityId,
            saved.getFileName() + " (" + saved.getStorageProvider() + ", " + saved.getSizeBytes() + " bytes)");
        return toView(saved);
    }

    public List<AttachmentView> list(Enums.AttachmentEntityType entityType, Long entityId) {
        return repo.findByEntityTypeAndEntityIdOrderByCreatedAtDesc(entityType, entityId)
            .stream().map(this::toView).toList();
    }

    public Attachment getOrThrow(Long id) {
        return repo.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Attachment not found"));
    }

    public byte[] downloadLocal(Attachment a) {
        if (!"LOCAL".equals(a.getStorageProvider())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use presigned S3 URL to download this file");
        }
        return storage.readLocalBytes(a.getStorageKey());
    }

    private void verifyEntityExists(Enums.AttachmentEntityType type, Long id) {
        boolean exists = switch (type) {
            case EMERGENCY -> emergencies.existsById(id);
            case SHIPMENT -> shipments.existsById(id);
        };
        if (!exists) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, type + " #" + id + " not found");
        }
    }

    private AttachmentView toView(Attachment a) {
        return new AttachmentView(
            a.getId(),
            a.getEntityType(),
            a.getEntityId(),
            a.getFileName(),
            a.getContentType(),
            a.getSizeBytes(),
            a.getStorageProvider(),
            storage.createDownloadUrl(a.getStorageKey(), a.getStorageProvider(), a.getId()),
            a.getUploadedBy() == null ? "system" : a.getUploadedBy().getEmail(),
            a.getCreatedAt()
        );
    }
}
