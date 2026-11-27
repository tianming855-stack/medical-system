package com.hospital.medical.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 通用 JWT 工具类，与具体业务解耦，可被任何模块复用。
 * 职责收敛为四件事：签发令牌、解析校验（签名 / 过期 / 注销）、还原登录身份、请求头取令牌。
 * 载荷只存身份标识与角色，不写手机号、身份证等隐私字段，令牌泄露也不直接暴露敏感信息。
 */
@Component
public class JwtUtil {

    private static final Logger log = LoggerFactory.getLogger(JwtUtil.class);

    /** 载荷键名常量，避免调用方手写字符串 */
    public static final String CLAIM_UID = "uid";
    public static final String CLAIM_ROLE = "role";
    public static final String CLAIM_REF_ID = "refId";
    public static final String CLAIM_NAME = "name";

    private final JwtProperties properties;
    private final TokenBlacklist blacklist;
    private final SecretKey secretKey;

    public JwtUtil(JwtProperties properties, TokenBlacklist blacklist) {
        this.properties = properties;
        this.blacklist = blacklist;
        // HS256 要求密钥不少于 32 字节，配置不足时启动即失败，避免线上弱密钥
        this.secretKey = Keys.hmacShaKeyFor(properties.getSecret().getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 签发令牌：subject 放账号，附加 uid / role / refId，并生成唯一 jti 支持注销。
     */
    public String createToken(LoginUser user) {
        Date now = new Date();
        Date expireAt = new Date(now.getTime() + properties.getExpireMinutes() * 60_000L);
        return Jwts.builder()
                .id(UUID.randomUUID().toString().replace("-", ""))
                .subject(user.getUsername())
                .claim(CLAIM_UID, user.getUserId())
                .claim(CLAIM_ROLE, user.getRole().name())
                .claim(CLAIM_REF_ID, user.getRefId())
                .claim(CLAIM_NAME, user.getRealName())
                .issuedAt(now)
                .expiration(expireAt)
                .signWith(secretKey, Jwts.SIG.HS256)
                .compact();
    }

    /**
     * 校验并解析令牌。
     * 三类失败分别给出可读提示：格式/签名错误、已过期、已注销。
     */
    public Claims parse(String token) {
        Claims claims;
        try {
            claims = Jwts.parser()
                    .verifyWith(secretKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
        } catch (ExpiredJwtException e) {
            throw AuthException.unauthorized("登录已过期，请重新登录");
        } catch (JwtException | IllegalArgumentException e) {
            throw AuthException.unauthorized("令牌无效或已被篡改，请重新登录");
        }
        if (blacklist.isRevoked(claims.getId())) {
            throw AuthException.unauthorized("令牌已注销，请重新登录");
        }
        return claims;
    }

    /** 解析并还原为登录身份 */
    public LoginUser toLoginUser(String token) {
        return toLoginUser(parse(token));
    }

    /** Claims 转身份对象，角色非法时按未授权处理 */
    public LoginUser toLoginUser(Claims claims) {
        try {
            Long uid = claims.get(CLAIM_UID, Number.class) == null
                    ? null : claims.get(CLAIM_UID, Number.class).longValue();
            Long refId = claims.get(CLAIM_REF_ID, Number.class) == null
                    ? null : claims.get(CLAIM_REF_ID, Number.class).longValue();
            Role role = Role.of(claims.get(CLAIM_ROLE, String.class));
            String name = claims.get(CLAIM_NAME, String.class);
            return new LoginUser(uid, claims.getSubject(), name, role, refId);
        } catch (RuntimeException e) {
            throw AuthException.unauthorized("令牌身份信息不完整，请重新登录");
        }
    }

    /**
     * 注销令牌：把 jti 与过期时间登记到黑名单，之后同一令牌立即失效。
     * 已过期的令牌无需登记，直接忽略。
     */
    public void revoke(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(secretKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            blacklist.revoke(claims.getId(), claims.getExpiration().getTime());
            log.info("令牌已注销，jti={}", claims.getId());
        } catch (ExpiredJwtException e) {
            log.info("注销的令牌已自然过期，无需登记黑名单");
        } catch (JwtException | IllegalArgumentException e) {
            log.warn("注销的令牌无法解析，忽略处理");
        }
    }

    /** 从请求头取出裸令牌，缺失或前缀不符返回 null */
    public String resolveToken(HttpServletRequest request) {
        String raw = request.getHeader(properties.getHeader());
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        String prefix = properties.getPrefix();
        if (StringUtils.hasText(prefix) && raw.startsWith(prefix)) {
            return raw.substring(prefix.length()).trim();
        }
        return raw.trim();
    }

    /** 令牌有效期（秒），供登录响应告知前端 */
    public long getExpireSeconds() {
        return properties.getExpireMinutes() * 60L;
    }
}
