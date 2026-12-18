package com.hospital.medical.controller;

import com.hospital.medical.common.Result;
import com.hospital.medical.guard.BookingGuard;
import com.hospital.medical.guard.CircuitBreaker;
import com.hospital.medical.security.RequireRole;
import com.hospital.medical.security.Role;
import jakarta.annotation.Resource;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 稳定性运维接口：查看限流/熔断实时状态、开关故障注入、人工复位。
 * 只对管理员开放，生产环境应再叠加内网访问控制。
 */
@RestController
@RequestMapping("/api/v1/ops/guard")
@RequireRole(Role.ADMIN)
public class GuardController {

    @Resource
    private BookingGuard bookingGuard;
    @Resource
    private CircuitBreaker circuitBreaker;
    @Resource
    private com.hospital.medical.guard.GuardProperties guardProperties;

    /** 限流参数 + 熔断器快照 */
    @GetMapping("/status")
    public Result<Map<String, Object>> status() {
        return Result.ok(bookingGuard.status());
    }

    /** 打开/关闭故障注入，用于演示熔断打开与自动恢复 */
    @PostMapping("/fault")
    public Result<Map<String, Object>> fault(@RequestParam boolean enabled) {
        bookingGuard.setFaultInjected(enabled);
        return Result.ok("故障注入状态：" + (enabled ? "开启" : "关闭"), bookingGuard.status());
    }

    /** 熔断器人工复位 */
    @PostMapping("/reset")
    public Result<String> reset() {
        bookingGuard.reset();
        return Result.ok("已复位", circuitBreaker.snapshot().get("state").toString());
    }

    /**
     * 运行期调整限流阈值：压测与演示时按需放大或关闭，
     * 生产环境应由配置中心下发，这里仅作为实验中的动态调参入口。
     */
    @PostMapping("/ratelimit")
    public Result<Map<String, Object>> rateLimit(
            @RequestParam(required = false) Boolean enabled,
            @RequestParam(required = false) Integer capacity,
            @RequestParam(required = false) Integer windowSeconds) {
        if (enabled != null) {
            guardProperties.getRateLimit().setEnabled(enabled);
        }
        if (capacity != null) {
            guardProperties.getRateLimit().setCapacity(capacity);
        }
        if (windowSeconds != null) {
            guardProperties.getRateLimit().setWindowSeconds(windowSeconds);
        }
        return Result.ok("限流参数已更新", bookingGuard.status());
    }
}
