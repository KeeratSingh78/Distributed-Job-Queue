package com.keerat.jobqueue.repository;

import com.keerat.jobqueue.domain.Job;
import com.keerat.jobqueue.domain.JobStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface JobRepository extends JpaRepository<Job, UUID> {

    /**
     * The most critical query in the entire system.
     * Atomically picks up one PENDING job using SKIP LOCKED to prevent race conditions.
     */
    @Query(value = """
        SELECT * FROM jobs 
        WHERE status = 'PENDING' 
        AND run_at <= :now 
        ORDER BY priority DESC, created_at ASC 
        LIMIT 1 
        FOR UPDATE SKIP LOCKED
        """, nativeQuery = true)
    Optional<Job> findNextPendingJob(@Param("now") LocalDateTime now);

    /**
     * Count jobs by status
     */
    long countByStatus(JobStatus status);

    /**
     * Find jobs by status with pagination
     */
    Page<Job> findByStatus(JobStatus status, Pageable pageable);

    /**
     * Find jobs by type and status
     */
    Page<Job> findByTypeAndStatus(String type, JobStatus status, Pageable pageable);

    /**
     * Find jobs assigned to a specific worker
     */
    List<Job> findByWorkerIdAndStatus(String workerId, JobStatus status);

    /**
     * Find all jobs by status (for testing/stats)
     */
    List<Job> findByStatus(JobStatus status);

    /**
     * Find jobs by status and worker ID
     */
    List<Job> findByStatusAndWorkerId(JobStatus status, String workerId);

    /**
     * Find failed jobs ready for retry
     */
    @Query("SELECT j FROM Job j WHERE j.status = 'FAILED' AND j.nextRetryAt <= :now")
    List<Job> findJobsReadyForRetry(@Param("now") LocalDateTime now);

    /**
     * Find running jobs for stale workers (for recovery)
     */
    @Query("SELECT j FROM Job j WHERE j.status = 'RUNNING' AND j.workerId IN :workerIds")
    List<Job> findRunningJobsByWorkerIds(@Param("workerIds") List<String> workerIds);

    // =========================================================
    // Phase 3: Job Dependencies
    // =========================================================

    /**
     * Find all child jobs waiting on a specific parent job.
     */
    List<Job> findByParentJobId(UUID parentJobId);

    /**
     * Find BLOCKED child jobs of a specific parent.
     */
    @Query("SELECT j FROM Job j WHERE j.parentJobId = :parentId AND j.status = 'BLOCKED'")
    List<Job> findBlockedChildrenOf(@Param("parentId") UUID parentId);

    // =========================================================
    // Phase 3: Rate Limiting
    // =========================================================

    /**
     * Count how many jobs of a given type were created since the given timestamp.
     * Used to enforce per-type sliding-window rate limits.
     */
    @Query("SELECT COUNT(j) FROM Job j WHERE j.type = :type AND j.createdAt >= :since")
    long countByTypeCreatedAfter(@Param("type") String type, @Param("since") LocalDateTime since);

    // =========================================================
    // Phase 3: Priority Aging
    // =========================================================

    /**
     * Bulk priority boost — increments priority by :boost for all PENDING jobs
     * created before :cutoff whose priority is still below :maxPriority.
     * JPQL LEAST() maps to the underlying DB LEAST() function.
     */
    @Modifying
    @Query("UPDATE Job j SET j.priority = LEAST(j.priority + :boost, :maxPriority), j.updatedAt = :now " +
           "WHERE j.status = 'PENDING' AND j.createdAt <= :cutoff AND j.priority < :maxPriority")
    int boostPriorityForAging(@Param("boost") int boost,
                               @Param("maxPriority") int maxPriority,
                               @Param("cutoff") LocalDateTime cutoff,
                               @Param("now") LocalDateTime now);
}
