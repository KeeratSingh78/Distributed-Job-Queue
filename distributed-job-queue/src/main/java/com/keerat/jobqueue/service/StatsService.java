package com.keerat.jobqueue.service;

import com.keerat.jobqueue.domain.JobStatus;
import com.keerat.jobqueue.repository.JobRepository;
import com.keerat.jobqueue.repository.WorkerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class StatsService {
    
    private final JobRepository jobRepository;
    private final WorkerRepository workerRepository;
    
    /**
     * Get queue statistics
     */
    @Transactional(readOnly = true)
    public Map<String, Object> getQueueStats() {
        Map<String, Object> stats = new HashMap<>();
        
        stats.put("pending", jobRepository.countByStatus(JobStatus.PENDING));
        stats.put("running", jobRepository.countByStatus(JobStatus.RUNNING));
        stats.put("completed", jobRepository.countByStatus(JobStatus.COMPLETED));
        stats.put("failed", jobRepository.countByStatus(JobStatus.FAILED));
        stats.put("deadLetter", jobRepository.countByStatus(JobStatus.DEAD_LETTER));
        
        long activeWorkers = workerRepository.countActiveWorkers(
                LocalDateTime.now().minusSeconds(30));
        stats.put("activeWorkers", activeWorkers);
        
        stats.put("timestamp", LocalDateTime.now());
        
        return stats;
    }
}
