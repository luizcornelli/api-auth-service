package com.api.auth.service.ratelimit;

import io.github.bucket4j.distributed.ExpirationAfterWriteStrategy;
import io.github.bucket4j.distributed.proxy.ProxyManager;
import io.github.bucket4j.redis.lettuce.Bucket4jLettuce;
import io.lettuce.core.RedisClient;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.codec.ByteArrayCodec;
import io.lettuce.core.codec.RedisCodec;
import io.lettuce.core.codec.StringCodec;
import java.time.Duration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;

/** Buckets do Bucket4j armazenados no Redis (compare-and-swap), compartilhados entre instâncias. */
@Configuration(proxyBeanMethods = false)
class RedisRateLimitConfig {

    @Bean(destroyMethod = "close")
    StatefulRedisConnection<String, byte[]> bucket4jRedisConnection(LettuceConnectionFactory connectionFactory) {
        var client = (RedisClient) connectionFactory.getRequiredNativeClient();
        return client.connect(RedisCodec.of(StringCodec.UTF8, ByteArrayCodec.INSTANCE));
    }

    @Bean
    ProxyManager<String> bucket4jProxyManager(StatefulRedisConnection<String, byte[]> connection) {
        return Bucket4jLettuce.casBasedBuilder(connection)
                // a chave expira quando o bucket estaria cheio de novo: sem lixo no Redis
                .expirationAfterWrite(ExpirationAfterWriteStrategy.basedOnTimeForRefillingBucketUpToMax(Duration.ofSeconds(10)))
                .build();
    }

    @Bean
    BucketResolver bucketResolver(ProxyManager<String> proxyManager) {
        return (key, configuration) -> proxyManager.builder().build(key, () -> configuration);
    }
}
