package com.quizmaster.ai.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

/** Single-row settings (id = 1). Admins switch the student AI tools on or off. */
@Entity
@Table(name = "ai_settings")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiSettings {
    @Id
    private Long id;

    @Column(name = "student_features_enabled", nullable = false)
    private Boolean studentFeaturesEnabled;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;
}
