package com.quizmaster.ai.repository;

import com.quizmaster.ai.entity.PracticeQuiz;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PracticeQuizRepository extends JpaRepository<PracticeQuiz, Long> {
    List<PracticeQuiz> findByUserIdOrderByCreatedAtDesc(Long userId);

    Optional<PracticeQuiz> findByUuidAndUserId(UUID uuid, Long userId);
}
