package com.keerat.jobqueue.service;

import com.keerat.jobqueue.domain.Job;
import com.keerat.jobqueue.domain.JobStatus;
import com.keerat.jobqueue.repository.JobRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Manages parent/child job dependency relationships.
 *
 * Flow:
 *   1. A child job is created with parentJobId set → status = BLOCKED
 *   2. When the parent job COMPLETES, checkAndUnblockChildren() is called
 *   3. BLOCKED children transition to PENDING and become eligible for pickup
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class JobDependencyService {

    private final JobRepository jobRepository;

    /**
     * Called after a job completes. Finds all BLOCKED children of that job
     * and sets them to PENDING so workers can pick them up.
     *
     * @param completedJobId the ID of the job that just completed
     * @return number of child jobs unblocked
     */
    @Transactional
    public int checkAndUnblockChildren(UUID completedJobId) {
        List<Job> blocked = jobRepository.findBlockedChildrenOf(completedJobId);
        if (blocked.isEmpty()) {
            return 0;
        }

        LocalDateTime now = LocalDateTime.now();
        for (Job child : blocked) {
            child.setStatus(JobStatus.PENDING);
            child.setUpdatedAt(now);
            jobRepository.save(child);
            log.info("Child job unblocked: id={}, type={}, parent={}",
                    child.getId(), child.getType(), completedJobId);
        }

        log.info("Unblocked {} child jobs after parent {} completed", blocked.size(), completedJobId);
        return blocked.size();
    }

    /**
     * Retrieve all child jobs of a given parent (any status).
     */
    @Transactional(readOnly = true)
    public List<Job> getChildJobs(UUID parentJobId) {
        return jobRepository.findByParentJobId(parentJobId);
    }

    /**
     * Validate that the parent job exists and is in a valid state for adding children.
     * Only PENDING or RUNNING parents can have child jobs added to them.
     *
     * @param parentJobId the parent to check
     * @throws IllegalArgumentException if parent doesn't exist or is in a terminal state
     */
    public void validateParent(UUID parentJobId) {
        Job parent = jobRepository.findById(parentJobId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Parent job not found: " + parentJobId));

        if (parent.getStatus() == JobStatus.COMPLETED
                || parent.getStatus() == JobStatus.DEAD_LETTER) {
            throw new IllegalArgumentException(
                    "Cannot add child to a " + parent.getStatus() + " job (id=" + parentJobId + "). " +
                    "Parent must be PENDING, BLOCKED, RUNNING, or FAILED.");
        }
    }
}
