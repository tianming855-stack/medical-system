package com.hospital.medical.security;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * 令牌注销黑名单。
 * JWT 本身无状态、无法直接作废，注销时把令牌唯一标识 jti 连同其过期时间登记下来，
 * 校验阶段先查黑名单即可实现"提前失效"。条目在过期后自动清理，避免内存无限增长。
 * 单实例部署使用内存实现；多实例或集群部署应替换为 Redis 共享存储。
 */
@Component
public class TokenBlacklist {

    /** jti -> 令牌过期时间戳（毫秒） */
    private final Map<String, Long> revoked = new ConcurrentHashMap<>();

    /** 清理阈值，条目超过该数量时顺带清理已过期记录 */
    private static final int CLEAN_THRESHOLD = 200;

    /** 登记注销 */
    public void revoke(String jti, long expireAtMillis) {
        if (jti == null || jti.isEmpty()) {
            return;
        }
        if (revoked.size() > CLEAN_THRESHOLD) {
            cleanup();
        }
        revoked.put(jti, expireAtMillis);
    }

    /** 是否已注销；命中但已过期则顺手移除，视为自然失效 */
    public boolean isRevoked(String jti) {
        if (jti == null) {
            return false;
        }
        Long expireAt = revoked.get(jti);
        if (expireAt == null) {
            return false;
        }
        if (expireAt <= System.currentTimeMillis()) {
            revoked.remove(jti);
            return false;
        }
        return true;
    }

    public int size() {
        return revoked.size();
    }

    /** 移除已过期条目 */
    public void cleanup() {
        long now = System.currentTimeMillis();
        revoked.entrySet().removeIf(e -> e.getValue() <= now);
    }
}
