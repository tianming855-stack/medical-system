package com.hospital.medical.guard;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 限流、熔断、降级参数。集中放在 application.yml 的 medical.guard 下，便于按环境调整。
 */
@Component
@ConfigurationProperties(prefix = "medical.guard")
public class GuardProperties {

    private final RateLimit rateLimit = new RateLimit();
    private final Breaker breaker = new Breaker();

    /** 限流：滑动窗口内允许的最大请求数 */
    public static class RateLimit {
        private boolean enabled = true;
        private int capacity = 20;
        private int windowSeconds = 10;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public int getCapacity() {
            return capacity;
        }

        public void setCapacity(int capacity) {
            this.capacity = capacity;
        }

        public int getWindowSeconds() {
            return windowSeconds;
        }

        public void setWindowSeconds(int windowSeconds) {
            this.windowSeconds = windowSeconds;
        }
    }

    /** 熔断：窗口内失败率超阈值即打开，等待期后放一个探测请求 */
    public static class Breaker {
        private boolean enabled = true;
        private int windowSize = 20;
        private int minCalls = 10;
        private double failureRate = 0.5;
        private int openSeconds = 15;
        private String degradeMessage = "挂号服务正在保护中，请 15 秒后重试或改用电话预约";

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public int getWindowSize() {
            return windowSize;
        }

        public void setWindowSize(int windowSize) {
            this.windowSize = windowSize;
        }

        public int getMinCalls() {
            return minCalls;
        }

        public void setMinCalls(int minCalls) {
            this.minCalls = minCalls;
        }

        public double getFailureRate() {
            return failureRate;
        }

        public void setFailureRate(double failureRate) {
            this.failureRate = failureRate;
        }

        public int getOpenSeconds() {
            return openSeconds;
        }

        public void setOpenSeconds(int openSeconds) {
            this.openSeconds = openSeconds;
        }

        public String getDegradeMessage() {
            return degradeMessage;
        }

        public void setDegradeMessage(String degradeMessage) {
            this.degradeMessage = degradeMessage;
        }
    }

    public RateLimit getRateLimit() {
        return rateLimit;
    }

    public Breaker getBreaker() {
        return breaker;
    }
}
