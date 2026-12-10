package com.quizmaster.ai.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

/**
 * A student's private AI practice quiz. Never part of official results,
 * leaderboards or analytics; only its owner can see it.
 */
@Entity
@Table(name = "practice_quizzes", indexes = @Index(name = "idx_practice_user", columnList = "user_id"))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PracticeQuiz {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "uuid", nullable = false, unique = true)
    private UUID uuid;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    /** PROMPT, FILE or WEAK_SPOTS. */
    @Column(name = "source", nullable = false, length = 20)
    private String source;

    /** The prompt, file name, or the official quiz it came from. */
    @Column(name = "source_label", length = 300)
    private String sourceLabel;

    @Column(name = "difficulty", length = 20)
    private String difficulty;

    @Column(name = "questions_json", nullable = false, columnDefinition = "TEXT")
    private String questionsJson;

    @Column(name = "question_count", nullable = false)
    private Integer questionCount;

    @Column(name = "last_score")
    private Integer lastScore;

    @Column(name = "best_score")
    private Integer bestScore;

    @Column(name = "times_taken", nullable = false)
    private Integer timesTaken;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;
}
