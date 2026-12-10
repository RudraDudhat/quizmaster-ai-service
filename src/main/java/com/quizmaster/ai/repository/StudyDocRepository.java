package com.quizmaster.ai.repository;

import com.quizmaster.ai.entity.StudyDoc;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface StudyDocRepository extends JpaRepository<StudyDoc, Long> {
    List<StudyDoc> findByUserIdOrderByUpdatedAtDesc(Long userId);

    Optional<StudyDoc> findByUuidAndUserId(UUID uuid, Long userId);
}
