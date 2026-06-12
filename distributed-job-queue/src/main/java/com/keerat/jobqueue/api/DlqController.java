package com.keerat.jobqueue.api;

import com.keerat.jobqueue.api.dto.DeadLetterJobResponse;
import com.keerat.jobqueue.api.dto.JobResponse;
import com.keerat.jobqueue.domain.DeadLetterJob;
import com.keerat.jobqueue.domain.Job;
import com.keerat.jobqueue.service.DeadLetterService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/dlq")
@RequiredArgsConstructor
public class DlqController {
    
    private final DeadLetterService deadLetterService;
    
    /**
     * List all dead letter jobs
     * GET /api/dlq
     */
    @GetMapping
    public ResponseEntity<Page<DeadLetterJobResponse>> listDeadLetterJobs(
            @RequestParam(required = false) String type,
            Pageable pageable) {
        
        Page<DeadLetterJob> dlqJobs = type != null
                ? deadLetterService.listDeadLetterJobsByType(type, pageable)
                : deadLetterService.listDeadLetterJobs(pageable);
        
        Page<DeadLetterJobResponse> response = dlqJobs.map(DeadLetterJobResponse::fromDeadLetterJob);
        return ResponseEntity.ok(response);
    }
    
    /**
     * Replay a dead letter job (create new job from DLQ entry)
     * POST /api/dlq/{id}/replay
     */
    @PostMapping("/{id}/replay")
    public ResponseEntity<JobResponse> replayDeadLetterJob(@PathVariable UUID id) {
        try {
            Job newJob = deadLetterService.replayDeadLetterJob(id);
            return ResponseEntity.ok(JobResponse.fromJob(newJob));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        }
    }
    
    /**
     * Permanently delete a dead letter job
     * DELETE /api/dlq/{id}
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteDeadLetterJob(@PathVariable UUID id) {
        boolean deleted = deadLetterService.deleteDeadLetterJob(id);
        return deleted
                ? ResponseEntity.noContent().build()
                : ResponseEntity.notFound().build();
    }
    
    /**
     * Get DLQ statistics
     * GET /api/dlq/stats
     */
    @GetMapping("/stats")
    public ResponseEntity<Map<String, Object>> getStats() {
        Map<String, Object> stats = new HashMap<>();
        stats.put("totalCount", deadLetterService.getDeadLetterJobCount());
        return ResponseEntity.ok(stats);
    }
}
