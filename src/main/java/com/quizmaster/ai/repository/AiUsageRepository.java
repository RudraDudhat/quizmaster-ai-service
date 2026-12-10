package com.quizmaster.ai.repository;

import com.quizmaster.ai.entity.AiUsage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Collection;

public interface AiUsageRepository extends JpaRepository<AiUsage, Long> {
    long countByUserIdAndFeatureInAndSuccessTrueAndCreatedAtAfter(Long userId, Collection<String> features, Instant after);
}
