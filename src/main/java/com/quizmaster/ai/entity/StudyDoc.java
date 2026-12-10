package com.quizmaster.ai.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

/**
 * A document a student uploaded to study from. The file itself lives only in
 * Gemini's file store (about 48 hours); we keep the overview and the chat.
 */
@Entity
@Table(name = "study_docs", indexes = @Index(name = "idx_study_doc_user", columnList = "user_id"))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StudyDoc {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "uuid", nullable = false, unique = true)
    private UUID uuid;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "file_name", length = 300)
    private String fileName;

    @Column(name = "mime_type", length = 100)
    private String mimeType;

    @Column(name = "size_bytes")
    private Long sizeBytes;

    /** Gemini file id ("files/abc") and URI; empty once the file is gone. */
    @Column(name = "gemini_file_name", length = 200)
    private String geminiFileName;

    @Column(name = "gemini_file_uri", length = 500)
    private String geminiFileUri;

    @Column(name = "file_expires_at")
    private Instant fileExpiresAt;

    @Column(name = "summary", columnDefinition = "TEXT")
    private String summary;

    @Column(name = "topics_json", columnDefinition = "TEXT")
    private String topicsJson;

    @Column(name = "terms_json", columnDefinition = "TEXT")
    private String termsJson;

    @Column(name = "message_count", nullable = false)
    private Integer messageCount;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;
}
