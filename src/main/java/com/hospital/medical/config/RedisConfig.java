package com.hospital.medical.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * Redis 配置。
 * 统一使用 StringRedisTemplate：键与值都以字符串形态落库，
 * 值由业务层序列化为 JSON，便于在 redis-cli 中直接查看与排障，
 * 也避免 JDK 序列化产生的乱码和跨语言不兼容问题。
 */
@Configuration
public class RedisConfig {

    @Bean
    public StringRedisTemplate stringRedisTemplate(RedisConnectionFactory factory) {
        StringRedisTemplate template = new StringRedisTemplate(factory);
        template.setEnableTransactionSupport(false);
        return template;
    }
}
