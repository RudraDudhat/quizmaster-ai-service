package com.quizmaster.ai.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

/** One turn of a study chat: the student's question or the AI's answer. */
@Entity
@Table(name = "study_messages", indexes = @Index(name = "idx_study_msg_doc", columnList = "doc_id"))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StudyMessage {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "doc_id", nullable = false)
    private Long docId;

    /** STUDENT or AI. */
    @Column(name = "role", nullable = false, length = 10)
    private String role;

    @Column(name = "content", nullable = false, columnDefinition = "TEXT")
    private String content;

    /** AI answers: pages of the document the answer comes from, as a JSON array. */
    @Column(name = "pages_json", length = 500)
    private String pagesJson;

    /** AI answers: false when the document doesn't cover the question. */
    @Column(name = "in_document")
    private Boolean inDocument;

    /** AI answers: explanation that goes beyond the notes (general knowledge), shown separately. */
    @Column(name = "beyond_notes", columnDefinition = "TEXT")
    private String beyondNotes;

    /** AI answers: a Mermaid diagram, already checked for unsafe directives. */
    @Column(name = "diagram", columnDefinition = "TEXT")
    private String diagram;

    /** AI answers: a real image from Wikimedia Commons (url, page, title, credit, license) as JSON. */
    @Column(name = "image_json", columnDefinition = "TEXT")
    private String imageJson;

    /** AI answers: ANSWER, or DECLINE when the request wasn't appropriate. */
    @Column(name = "kind", length = 10)
    private String kind;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
