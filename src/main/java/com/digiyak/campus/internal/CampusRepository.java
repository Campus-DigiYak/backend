package com.digiyak.campus.internal;

import com.digiyak.campus.domain.Campus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;
import java.util.Optional;

public interface CampusRepository extends JpaRepository<Campus, UUID> {

    List<Campus> findAllByActiveTrueOrderByNameAsc();

    Optional<Campus> findByIdAndActiveTrue(UUID id);

    boolean existsByCodeIgnoreCase(String code);
}
