package com.keerat.jobqueue.api;

import com.keerat.jobqueue.domain.Worker;
import com.keerat.jobqueue.repository.WorkerRepository;
import com.keerat.jobqueue.service.StatsService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class StatsController {
    
    private final StatsService statsService;
    private final WorkerRepository workerRepository;
    
    /**
     * Get queue statistics
     * GET /api/stats
     */
    @GetMapping("/stats")
    public ResponseEntity<Map<String, Object>> getStats() {
        Map<String, Object> stats = statsService.getQueueStats();
        return ResponseEntity.ok(stats);
    }
    
    /**
     * Get active workers
     * GET /api/workers
     */
    @GetMapping("/workers")
    public ResponseEntity<List<Worker>> getWorkers() {
        LocalDateTime threshold = LocalDateTime.now().minusSeconds(30);
        List<Worker> activeWorkers = workerRepository.findActiveWorkers(threshold);
        return ResponseEntity.ok(activeWorkers);
    }
}
