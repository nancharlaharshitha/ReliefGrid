package com.reliefgrid.repository;

import com.reliefgrid.model.AllocationRun;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface AllocationRunRepository extends JpaRepository<AllocationRun, Long> {
    List<AllocationRun> findTop20ByOrderByCreatedAtDescIdDesc();
    Optional<AllocationRun> findFirstByOrderByCreatedAtDescIdDesc();
}
