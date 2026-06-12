package com.keerat.jobqueue.repository;

import com.keerat.jobqueue.domain.Job;
import com.keerat.jobqueue.domain.JobStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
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
    @Lock(LockModeType.PESSIMISTIC_WRITE)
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
}
