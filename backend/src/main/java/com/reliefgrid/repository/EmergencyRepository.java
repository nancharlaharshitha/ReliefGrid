package com.reliefgrid.repository;

import com.reliefgrid.model.Emergency;
import com.reliefgrid.model.Enums;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface EmergencyRepository extends JpaRepository<Emergency, Long> {
    List<Emergency> findAllByOrderByCreatedAtDescIdDesc();
    long countByStatus(Enums.EmergencyStatus status);
}
