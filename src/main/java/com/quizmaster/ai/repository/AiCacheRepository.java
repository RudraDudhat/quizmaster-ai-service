package com.quizmaster.ai.repository;

import com.quizmaster.ai.entity.AiCache;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AiCacheRepository extends JpaRepository<AiCache, Long> {
    Optional<AiCache> findByCacheKey(String cacheKey);
}
