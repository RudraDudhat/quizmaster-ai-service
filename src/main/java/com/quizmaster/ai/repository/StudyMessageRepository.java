package com.quizmaster.ai.repository;

import com.quizmaster.ai.entity.StudyMessage;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface StudyMessageRepository extends JpaRepository<StudyMessage, Long> {
    List<StudyMessage> findByDocIdOrderByIdAsc(Long docId);

    /** Newest first; reversed by the caller to build the chat context. */
    List<StudyMessage> findByDocIdOrderByIdDesc(Long docId, Pageable pageable);

    @Modifying
    @Query("DELETE FROM StudyMessage m WHERE m.docId = :docId")
    void deleteByDocId(@Param("docId") Long docId);
}
