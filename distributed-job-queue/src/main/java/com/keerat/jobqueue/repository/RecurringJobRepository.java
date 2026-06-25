package com.keerat.jobqueue.repository;

import com.keerat.jobqueue.domain.RecurringJob;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface RecurringJobRepository extends JpaRepository<RecurringJob, UUID> {

    /**
     * Find a recurring job schedule by its unique name.
     */
    Optional<RecurringJob> findByName(String name);

    /**
     * Find all enabled recurring job schedules.
     */
    List<RecurringJob> findByEnabledTrue();

    /**
     * Find enabled recurring jobs whose next_run_at is in the past — i.e., due to fire.
     * The scheduler calls this every 10 seconds.
     */
    @Query("SELECT r FROM RecurringJob r WHERE r.enabled = true AND r.nextRunAt <= :now")
    List<RecurringJob> findDueRecurringJobs(@Param("now") LocalDateTime now);

    /**
     * Check if a schedule name already exists (case-insensitive).
     */
    boolean existsByNameIgnoreCase(String name);
}
