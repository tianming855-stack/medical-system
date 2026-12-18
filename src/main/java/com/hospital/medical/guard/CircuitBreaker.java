package com.hospital.medical.guard;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import jakarta.annotation.Resource;

/**
 * 滑动窗口熔断器（CLOSED / OPEN / HALF_OPEN 三态）。
 *
 * <p>判定规则：最近 windowSize 次调用中，若样本数达到 minCalls 且失败率不低于 failureRate，
 * 立即打开熔断 15 秒；打开期间所有请求直接失败（走降级文案），不再压数据库；
 * 等待期结束后进入半开状态，只放 1 个探测请求通过，成功即关闭、失败立即重新打开。</p>
 *
 * <p>实现要点：窗口用固定长度双端队列保存布尔结果，失败率按“失败数 / 样本数”实时计算，
 * 相比统计总量，滑动窗口能快速感知故障恢复，不会因历史成功过多而迟迟不熔断。</p>
 */
@Component
public class CircuitBreaker {

    private static final Logger log = LoggerFactory.getLogger(CircuitBreaker.class);
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    public enum State { CLOSED, OPEN, HALF_OPEN }

    @Resource
    private GuardProperties properties;

    private final Deque<Boolean> window = new ArrayDeque<>();

    private State state = State.CLOSED;
    private long openAtMillis;
    private boolean halfOpenProbeTaken;
    private long totalCalls;
    private long totalFailures;
    private long rejectedCalls;
    private long openedCount;
    private String lastOpenReason = "-";
    private LocalDateTime lastOpenTime;

    /**
     * 申请一次调用许可。
     *
     * @return true 允许调用；false 处于熔断打开期，调用方应直接走降级逻辑
     */
    public synchronized boolean tryAcquire() {
        if (!properties.getBreaker().isEnabled()) {
            return true;
        }
        if (state == State.OPEN) {
            long elapsed = System.currentTimeMillis() - openAtMillis;
            if (elapsed >= properties.getBreaker().getOpenSeconds() * 1000L) {
                state = State.HALF_OPEN;
                halfOpenProbeTaken = false;
                log.info("熔断器进入半开状态，放行探测请求");
            } else {
                rejectedCalls++;
                return false;
            }
        }
        if (state == State.HALF_OPEN) {
            if (halfOpenProbeTaken) {
                rejectedCalls++;
                return false;
            }
            halfOpenProbeTaken = true;
        }
        return true;
    }

    /** 调用成功：半开状态直接关闭熔断，正常状态累计样本 */
    public synchronized void recordSuccess() {
        totalCalls++;
        if (state == State.HALF_OPEN) {
            state = State.CLOSED;
            window.clear();
            halfOpenProbeTaken = false;
            log.info("探测成功，熔断器关闭，恢复流量");
            return;
        }
        push(true);
    }

    /** 调用失败：累计样本，必要时打开熔断 */
    public synchronized void recordFailure() {
        totalCalls++;
        totalFailures++;
        if (state == State.HALF_OPEN) {
            open("探测请求失败");
            return;
        }
        push(false);
        evaluate();
    }

    private void push(boolean success) {
        int windowSize = properties.getBreaker().getWindowSize();
        window.addLast(success);
        while (window.size() > windowSize) {
            window.removeFirst();
        }
    }

    private void evaluate() {
        GuardProperties.Breaker config = properties.getBreaker();
        if (window.size() < config.getMinCalls()) {
            return;
        }
        long failures = window.stream().filter(ok -> !ok).count();
        double rate = (double) failures / window.size();
        if (rate >= config.getFailureRate()) {
            open(String.format("最近 %d 次调用失败率 %.0f%%", window.size(), rate * 100));
        }
    }

    private void open(String reason) {
        state = State.OPEN;
        openAtMillis = System.currentTimeMillis();
        halfOpenProbeTaken = false;
        openedCount++;
        lastOpenReason = reason;
        lastOpenTime = LocalDateTime.now();
        log.warn("熔断器打开：{}，{} 秒内直接降级", reason, properties.getBreaker().getOpenSeconds());
    }

    /** 人工复位，运维排障后使用 */
    public synchronized void reset() {
        state = State.CLOSED;
        window.clear();
        halfOpenProbeTaken = false;
        totalCalls = 0;
        totalFailures = 0;
        rejectedCalls = 0;
        openedCount = 0;
        lastOpenReason = "-";
        lastOpenTime = null;
    }

    /** 供监控接口输出当前状态 */
    public synchronized Map<String, Object> snapshot() {
        GuardProperties.Breaker config = properties.getBreaker();
        long failures = window.stream().filter(ok -> !ok).count();
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("state", state.name());
        map.put("windowSize", window.size());
        map.put("windowFailures", failures);
        map.put("windowFailureRate", window.isEmpty() ? 0.0 : Math.round((double) failures / window.size() * 1000) / 10.0);
        map.put("threshold", config.getFailureRate() * 100);
        map.put("minCalls", config.getMinCalls());
        map.put("openSeconds", config.getOpenSeconds());
        map.put("totalCalls", totalCalls);
        map.put("totalFailures", totalFailures);
        map.put("rejectedCalls", rejectedCalls);
        map.put("openedCount", openedCount);
        map.put("lastOpenReason", lastOpenReason);
        map.put("lastOpenTime", lastOpenTime == null ? "-" : lastOpenTime.format(TIME_FMT));
        if (state == State.OPEN) {
            long left = config.getOpenSeconds() * 1000L - (System.currentTimeMillis() - openAtMillis);
            map.put("openRemainMillis", Math.max(left, 0));
        }
        return map;
    }
}

