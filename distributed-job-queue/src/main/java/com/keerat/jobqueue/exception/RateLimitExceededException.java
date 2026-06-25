package com.keerat.jobqueue.exception;

/**
 * Thrown when a job submission would exceed the configured rate limit
 * for that job type. Controllers should catch this and return HTTP 429.
 */
public class RateLimitExceededException extends RuntimeException {

    private final String jobType;
    private final long limit;
    private final long windowSeconds;

    public RateLimitExceededException(String jobType, long limit, long windowSeconds) {
        super(String.format(
            "Rate limit exceeded for job type '%s': max %d jobs per %d seconds",
            jobType, limit, windowSeconds));
        this.jobType = jobType;
        this.limit = limit;
        this.windowSeconds = windowSeconds;
    }

    public String getJobType() { return jobType; }
    public long getLimit() { return limit; }
    public long getWindowSeconds() { return windowSeconds; }
}
