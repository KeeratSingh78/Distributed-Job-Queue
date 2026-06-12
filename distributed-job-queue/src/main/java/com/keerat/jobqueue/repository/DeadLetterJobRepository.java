package com.keerat.jobqueue.repository;

import com.keerat.jobqueue.domain.DeadLetterJob;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.Map;
import java.util.UUID;

@Repository
public interface DeadLetterJobRepository extends JpaRepository<DeadLetterJob, UUID> {
    
    /**
     * Find dead letter jobs by type with pagination
     */
    Page<DeadLetterJob> findByType(String type, Pageable pageable);
    
    /**
     * Count dead letter jobs by type
     */
    long countByType(String type);
    
    /**
     * Get statistics: count of dead letter jobs grouped by type
     */
    @Query("SELECT d.type as type, COUNT(d) as count FROM DeadLetterJob d GROUP BY d.type")
    Page<Map<String, Object>> getStatsByType(Pageable pageable);
}
