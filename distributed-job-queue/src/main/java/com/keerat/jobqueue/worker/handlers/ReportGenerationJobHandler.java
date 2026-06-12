package com.keerat.jobqueue.worker.handlers;

import com.keerat.jobqueue.domain.Job;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Handler for REPORT_GENERATION jobs
 * High priority job - simulates PDF report generation
 */
@Component
@Slf4j
public class ReportGenerationJobHandler implements JobHandler {
    
    @Override
    public String getJobType() {
        return "REPORT_GENERATION";
    }
    
    @Override
    public void handle(Job job) throws Exception {
        Map<String, Object> payload = job.getPayload();
        
        String reportType = (String) payload.get("reportType");
        String userId = (String) payload.get("userId");
        String dateRange = (String) payload.get("dateRange");
        
        log.info("Generating report: type={}, userId={}, dateRange={}", 
                reportType, userId, dateRange);
        
        // Simulate report generation time
        Thread.sleep(1500);
        
        log.info("Report generated successfully: type={}, userId={}", reportType, userId);
    }
}
