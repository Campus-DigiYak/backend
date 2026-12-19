package com.digiyak.dispatch.internal;

import com.digiyak.dispatch.domain.RunnerProfile;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

/**
 * Spring Data JPA repository for {@code dispatch.runner_profiles}.
 */
public interface RunnerProfileRepository extends JpaRepository<RunnerProfile, UUID> {
}
