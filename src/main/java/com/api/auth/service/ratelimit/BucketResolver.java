package com.api.auth.service.ratelimit;

import io.github.bucket4j.Bucket;
import io.github.bucket4j.BucketConfiguration;

/** Obtém (ou cria) o bucket associado a uma chave. Em produção é distribuído via Redis. */
@FunctionalInterface
public interface BucketResolver {

    Bucket resolve(String key, BucketConfiguration configuration);
}
