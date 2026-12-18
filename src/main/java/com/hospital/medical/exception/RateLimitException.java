package com.hospital.medical.exception;

/**
 * 限流异常：请求超出配额时抛出，由全局处理器转成 429 与 Retry-After 头。
 */
public class RateLimitException extends BizException {

    private final long retryAfterMillis;
    private final int capacity;
    private final int windowSeconds;

    public RateLimitException(String message, long retryAfterMillis, int capacity, int windowSeconds) {
        super(429, message);
        this.retryAfterMillis = retryAfterMillis;
        this.capacity = capacity;
        this.windowSeconds = windowSeconds;
    }

    public long getRetryAfterMillis() {
        return retryAfterMillis;
    }

    public int getCapacity() {
        return capacity;
    }

    public int getWindowSeconds() {
        return windowSeconds;
    }
}
