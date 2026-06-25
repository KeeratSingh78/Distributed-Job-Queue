package com.keerat.jobqueue.service;

import com.keerat.jobqueue.exception.RateLimitExceededException;
import com.keerat.jobqueue.repository.JobRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * Enforces per-job-type rate limits using a DB-based sliding window.
 *
 * Configuration example (application.yml):
 * <pre>
 * rate-limit:
 *   enabled: true
 *   default-max-per-minute: 200
 *   rules:
 *     EMAIL: 100
 *     IMAGE_PROCESSING: 20
 *     REPORT_GENERATION: 10
 *     DATA_SYNC: 50
 * </pre>
 *
 * Why DB-based instead of in-memory?
 * Multiple API instances share the same rate limit window automatically,
 * because we count from the jobs table rather than local counters.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RateLimitService {

    private final JobRepository jobRepository;

    @Value("${rate-limit.enabled:true}")
    private boolean enabled;

    @Value("${rate-limit.default-max-per-minute:200}")
    private long defaultMaxPerMinute;

    @Value("${rate-limit.window-seconds:60}")
    private long windowSeconds;

    /**
     * Per-type limits injected via application.yml under rate-limit.rules.
     * Key = job type (e.g. "EMAIL"), Value = max jobs per window.
     */
    private Map<String, Long> rules = new HashMap<>();

    /**
     * Setter used by Spring when binding rate-limit.rules from YAML.
     */
    public void setRules(Map<String, Long> rules) {
        this.rules = rules != null ? rules : new HashMap<>();
    }

    /**
     * Check if a job submission is within rate limits.
     * Throws {@link RateLimitExceededException} if the limit is exceeded.
     *
     * @param jobType the type of job being submitted
     */
    public void checkRateLimit(String jobType) {
        if (!enabled) {
            return;
        }

        long limit = rules.getOrDefault(jobType, defaultMaxPerMinute);
        LocalDateTime since = LocalDateTime.now().minusSeconds(windowSeconds);
        long count = jobRepository.countByTypeCreatedAfter(jobType, since);

        if (count >= limit) {
            log.warn("Rate limit exceeded: type={}, count={}, limit={}, window={}s",
                    jobType, count, limit, windowSeconds);
            throw new RateLimitExceededException(jobType, limit, windowSeconds);
        }

        log.debug("Rate limit OK: type={}, count={}/{} in last {}s", jobType, count, limit, windowSeconds);
    }

    /**
     * Returns the effective rate limit for the given job type.
     */
    public long getLimitFor(String jobType) {
        return rules.getOrDefault(jobType, defaultMaxPerMinute);
    }
}
