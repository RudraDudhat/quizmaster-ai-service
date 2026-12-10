package com.quizmaster.ai.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

/** One row per AI call: who, what feature, tokens. Drives daily limits and the audit trail. */
@Entity
@Table(name = "ai_usage", indexes = @Index(name = "idx_ai_usage_user_time", columnList = "user_id, created_at"))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiUsage {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "role", length = 30)
    private String role;

    @Column(name = "feature", nullable = false, length = 40)
    private String feature;

    @Column(name = "success", nullable = false)
    private Boolean success;

    @Column(name = "input_tokens")
    private Integer inputTokens;

    @Column(name = "output_tokens")
    private Integer outputTokens;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
