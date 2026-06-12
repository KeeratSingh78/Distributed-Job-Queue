package com.keerat.jobqueue.worker.handlers;

import com.keerat.jobqueue.domain.Job;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Random;

/**
 * Handler for EMAIL jobs
 * Simulates email sending with 5% random failure rate
 */
@Component
@Slf4j
public class EmailJobHandler implements JobHandler {
    
    private final Random random = new Random();
    
    @Override
    public String getJobType() {
        return "EMAIL";
    }
    
    @Override
    public void handle(Job job) throws Exception {
        Map<String, Object> payload = job.getPayload();
        
        String to = (String) payload.get("to");
        String subject = (String) payload.get("subject");
        String body = (String) payload.get("body");
        
        log.info("Sending email: to={}, subject={}", to, subject);
        
        // Simulate processing time
        Thread.sleep(100);
        
        // 5% random failure to demonstrate retry mechanism
        if (random.nextDouble() < 0.05) {
            throw new Exception("Email service temporarily unavailable");
        }
        
        log.info("Email sent successfully: to={}, subject={}", to, subject);
    }
}
