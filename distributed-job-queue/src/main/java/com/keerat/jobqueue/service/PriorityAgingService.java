package com.keerat.jobqueue.service;

import com.keerat.jobqueue.repository.JobRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * Automatically boosts the priority of long-waiting PENDING jobs to prevent starvation.
 *
 * Algorithm:
 *   Every `intervalMinutes` minutes, find PENDING jobs older than `waitThresholdMinutes`
 *   whose priority < maxPriority (10). Increment their priority by `boostAmount`.
 *
 * Configuration (application.yml):
 * <pre>
 * priority:
 *   aging:
 *     enabled: true
 *     interval-minutes: 5
 *     wait-threshold-minutes: 5
 *     boost-amount: 1
 *     max-priority: 10
 * </pre>
 *
 * Example: A LOW priority (2) job waiting 15 minutes gets three boosts → priority 5.
 * It will eventually reach priority 10 and get processed before any new low-priority jobs.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PriorityAgingService {

    private final JobRepository jobRepository;

    @Value("${priority.aging.enabled:true}")
    private boolean enabled;

    @Value("${priority.aging.interval-minutes:5}")
    private int intervalMinutes;

    @Value("${priority.aging.wait-threshold-minutes:5}")
    private int waitThresholdMinutes;

    @Value("${priority.aging.boost-amount:1}")
    private int boostAmount;

    @Value("${priority.aging.max-priority:10}")
    private int maxPriority;

    /**
     * Runs every 5 minutes (hardcoded to avoid SpEL parsing issues with math expressions).
     * Boosts priority for any PENDING jobs that have been waiting too long.
     * The wait threshold is separately configurable via priority.aging.wait-threshold-minutes.
     */
    @Scheduled(fixedDelay = 300_000) // 5 minutes in ms
    @Transactional
    public void boostStaleJobPriorities() {
        if (!enabled) {
            return;
        }

        LocalDateTime cutoff = LocalDateTime.now().minusMinutes(waitThresholdMinutes);
        int boosted = jobRepository.boostPriorityForAging(boostAmount, maxPriority, cutoff, LocalDateTime.now());

        if (boosted > 0) {
            log.info("Priority aging: boosted {} PENDING jobs (waiting > {}min, +{} priority, cap={})",
                    boosted, waitThresholdMinutes, boostAmount, maxPriority);
        } else {
            log.debug("Priority aging: no eligible jobs found");
        }
    }
}
