package com.quizmaster.ai.repository;

import com.quizmaster.ai.entity.AiSettings;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AiSettingsRepository extends JpaRepository<AiSettings, Long> {
}
