package com.keerat.jobqueue.repository;

import com.keerat.jobqueue.domain.Worker;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface WorkerRepository extends JpaRepository<Worker, String> {
    
    /**
     * Find workers that haven't sent a heartbeat recently (considered dead)
     */
    @Query("SELECT w FROM Worker w WHERE w.lastHeartbeat < :threshold")
    List<Worker> findStaleWorkers(@Param("threshold") LocalDateTime threshold);
    
    /**
     * Find active workers (heartbeat within threshold)
     */
    @Query("SELECT w FROM Worker w WHERE w.lastHeartbeat >= :threshold")
    List<Worker> findActiveWorkers(@Param("threshold") LocalDateTime threshold);
    
    /**
     * Count active workers
     */
    @Query("SELECT COUNT(w) FROM Worker w WHERE w.lastHeartbeat >= :threshold")
    long countActiveWorkers(@Param("threshold") LocalDateTime threshold);
}
