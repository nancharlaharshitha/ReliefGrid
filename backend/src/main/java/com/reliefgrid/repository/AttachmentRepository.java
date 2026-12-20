package com.reliefgrid.repository;

import com.reliefgrid.model.Attachment;
import com.reliefgrid.model.Enums;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface AttachmentRepository extends JpaRepository<Attachment, Long> {
    List<Attachment> findByEntityTypeAndEntityIdOrderByCreatedAtDesc(Enums.AttachmentEntityType entityType, Long entityId);
}
