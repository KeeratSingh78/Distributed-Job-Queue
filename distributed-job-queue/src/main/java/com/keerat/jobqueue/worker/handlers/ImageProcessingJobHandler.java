package com.keerat.jobqueue.worker.handlers;

import com.keerat.jobqueue.domain.Job;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Random;

/**
 * Handler for IMAGE_PROCESSING jobs
 * Simulates image resizing with longer processing time
 */
@Component
@Slf4j
public class ImageProcessingJobHandler implements JobHandler {
    
    private final Random random = new Random();
    
    @Override
    public String getJobType() {
        return "IMAGE_PROCESSING";
    }
    
    @Override
    public void handle(Job job) throws Exception {
        Map<String, Object> payload = job.getPayload();
        
        String imageId = (String) payload.get("imageId");
        Integer width = (Integer) payload.get("width");
        Integer height = (Integer) payload.get("height");
        String format = (String) payload.get("format");
        
        log.info("Processing image: imageId={}, dimensions={}x{}, format={}", 
                imageId, width, height, format);
        
        // Simulate longer processing time (2-3 seconds)
        int processingTime = 2000 + random.nextInt(1000);
        Thread.sleep(processingTime);
        
        log.info("Image processed successfully: imageId={}, processingTimeMs={}", 
                imageId, processingTime);
    }
}
