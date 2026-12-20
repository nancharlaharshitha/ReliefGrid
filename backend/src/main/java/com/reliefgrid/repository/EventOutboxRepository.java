package com.reliefgrid.repository;

import com.reliefgrid.model.Enums;
import com.reliefgrid.model.EventOutbox;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface EventOutboxRepository extends JpaRepository<EventOutbox, Long> {
    List<EventOutbox> findTop50ByOrderByCreatedAtDescIdDesc();
    List<EventOutbox> findByStatusOrderByCreatedAtAsc(Enums.OutboxStatus status);
}
