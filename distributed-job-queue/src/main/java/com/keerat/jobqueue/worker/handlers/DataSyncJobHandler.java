package com.keerat.jobqueue.worker.handlers;

import com.keerat.jobqueue.domain.Job;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Handler for DATA_SYNC jobs
 * Simulates external API data synchronization
 */
@Component
@Slf4j
public class DataSyncJobHandler implements JobHandler {
    
    @Override
    public String getJobType() {
        return "DATA_SYNC";
    }
    
    @Override
    public void handle(Job job) throws Exception {
        Map<String, Object> payload = job.getPayload();
        
        String source = (String) payload.get("source");
        String destination = (String) payload.get("destination");
        Integer batchSize = (Integer) payload.get("batchSize");
        
        log.info("Syncing data: source={}, destination={}, batchSize={}", 
                source, destination, batchSize);
        
        // Simulate sync operation
        Thread.sleep(500);
        
        log.info("Data sync completed: source={}, destination={}, batchSize={}", 
                source, destination, batchSize);
    }
}
