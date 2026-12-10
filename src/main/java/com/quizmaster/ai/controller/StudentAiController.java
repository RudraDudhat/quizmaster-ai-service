package com.quizmaster.ai.controller;

import com.quizmaster.ai.dto.AiRequests;
import com.quizmaster.ai.dto.ApiResponse;
import com.quizmaster.ai.service.SettingsService;
import com.quizmaster.ai.service.StudentAiService;
import com.quizmaster.ai.service.StudyService;
import com.quizmaster.ai.service.UsageService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/student/ai")
@RequiredArgsConstructor
public class StudentAiController {

    private final StudentAiService studentAi;
    private final SettingsService settings;
    private final UsageService usage;
    private final StudyService study;

    @GetMapping("/status")
    public ResponseEntity<ApiResponse<Map<String, Object>>> status(@RequestHeader("X-User-Id") Long userId) {
        Map<String, Object> s = new LinkedHashMap<>(usage.status(userId, false));
        s.put("enabled", Boolean.TRUE.equals(settings.get().getStudentFeaturesEnabled()));
        return ResponseEntity.ok(ApiResponse.success("AI status", s));
    }

    /** S1: explain one answer of a submitted attempt. */
    @PostMapping("/attempts/{attemptUuid}/questions/{questionUuid}/explain")
    public ResponseEntity<ApiResponse<Map<String, Object>>> explain(
            @RequestHeader("X-User-Id") Long userId,
            @RequestHeader(value = "X-User-Role", required = false) String role,
            @PathVariable String attemptUuid, @PathVariable String questionUuid) {
        return ResponseEntity.ok(ApiResponse.success("Explained", studentAi.explain(userId, role, attemptUuid, questionUuid)));
    }

    /** S2: strengths, focus areas and a next step for a submitted attempt. */
    @PostMapping("/attempts/{attemptUuid}/summary")
    public ResponseEntity<ApiResponse<Map<String, Object>>> summary(
            @RequestHeader("X-User-Id") Long userId,
            @RequestHeader(value = "X-User-Role", required = false) String role,
            @PathVariable String attemptUuid) {
        return ResponseEntity.ok(ApiResponse.success("Summary ready", studentAi.summary(userId, role, attemptUuid)));
    }

    /** S3: a practice quiz on the questions the student missed. */
    @PostMapping("/practice/from-attempt/{attemptUuid}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> practiceFromAttempt(
            @RequestHeader("X-User-Id") Long userId,
            @RequestHeader(value = "X-User-Role", required = false) String role,
            @PathVariable String attemptUuid,
            @RequestParam(value = "count", defaultValue = "5") int count) {
        return ResponseEntity.ok(ApiResponse.success("Practice quiz ready",
                studentAi.practiceFromAttempt(userId, role, attemptUuid, count)));
    }

    /** S4: a practice quiz from a typed topic and/or an uploaded file. */
    @PostMapping(value = "/practice", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<Map<String, Object>>> practiceFromInput(
            @RequestHeader("X-User-Id") Long userId,
            @RequestHeader(value = "X-User-Role", required = false) String role,
            @RequestParam(value = "prompt", required = false) String prompt,
            @RequestParam(value = "count", defaultValue = "5") int count,
            @RequestParam(value = "difficulty", defaultValue = "MEDIUM") String difficulty,
            @RequestPart(value = "file", required = false) MultipartFile file) {
        return ResponseEntity.ok(ApiResponse.success("Practice quiz ready",
                studentAi.practiceFromInput(userId, role, prompt, count, difficulty, file)));
    }

    @GetMapping("/practice")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> list(@RequestHeader("X-User-Id") Long userId) {
        return ResponseEntity.ok(ApiResponse.success("Practice quizzes", studentAi.listPractice(userId)));
    }

    @GetMapping("/practice/{uuid}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> get(@RequestHeader("X-User-Id") Long userId,
                                                                @PathVariable String uuid) {
        return ResponseEntity.ok(ApiResponse.success("Practice quiz", studentAi.getPractice(userId, uuid)));
    }

    @PostMapping("/practice/{uuid}/score")
    public ResponseEntity<ApiResponse<Map<String, Object>>> score(@RequestHeader("X-User-Id") Long userId,
                                                                  @PathVariable String uuid,
                                                                  @RequestBody AiRequests.Score body) {
        return ResponseEntity.ok(ApiResponse.success("Score saved",
                studentAi.saveScore(userId, uuid, body == null ? null : body.score(), body == null ? null : body.total())));
    }

    @DeleteMapping("/practice/{uuid}")
    public ResponseEntity<ApiResponse<Void>> delete(@RequestHeader("X-User-Id") Long userId, @PathVariable String uuid) {
        studentAi.deletePractice(userId, uuid);
        return ResponseEntity.ok(ApiResponse.success("Deleted", null));
    }

    @PostMapping("/practice/{uuid}/report")
    public ResponseEntity<ApiResponse<Void>> report(@RequestHeader("X-User-Id") Long userId, @PathVariable String uuid,
                                                    @RequestBody AiRequests.Report body) {
        studentAi.report(userId, uuid, body == null ? null : body.questionIndex(), body == null ? null : body.reason());
        return ResponseEntity.ok(ApiResponse.success("Thanks, the problem was reported.", null));
    }

    // ─── Study from notes ────────────────────────────────

    @PostMapping(value = "/study", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<Map<String, Object>>> studyUpload(
            @RequestHeader("X-User-Id") Long userId,
            @RequestHeader(value = "X-User-Role", required = false) String role,
            @RequestPart(value = "file", required = false) MultipartFile file) {
        return ResponseEntity.ok(ApiResponse.success("Document ready", study.upload(userId, role, file)));
    }

    @GetMapping("/study")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> studyList(@RequestHeader("X-User-Id") Long userId) {
        return ResponseEntity.ok(ApiResponse.success("Documents", study.list(userId)));
    }

    @GetMapping("/study/{uuid}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> studyGet(@RequestHeader("X-User-Id") Long userId,
                                                                     @PathVariable String uuid) {
        return ResponseEntity.ok(ApiResponse.success("Document", study.get(userId, uuid)));
    }

    @PostMapping(value = "/study/{uuid}/file", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<Map<String, Object>>> studyReplaceFile(
            @RequestHeader("X-User-Id") Long userId,
            @RequestHeader(value = "X-User-Role", required = false) String role,
            @PathVariable String uuid,
            @RequestPart(value = "file", required = false) MultipartFile file) {
        return ResponseEntity.ok(ApiResponse.success("File uploaded", study.replaceFile(userId, role, uuid, file)));
    }

    @PostMapping("/study/{uuid}/ask")
    public ResponseEntity<ApiResponse<Map<String, Object>>> studyAsk(
            @RequestHeader("X-User-Id") Long userId,
            @RequestHeader(value = "X-User-Role", required = false) String role,
            @PathVariable String uuid,
            @RequestBody AiRequests.StudyAsk body) {
        return ResponseEntity.ok(ApiResponse.success("Answered",
                study.ask(userId, role, uuid, body == null ? null : body.question())));
    }

    /**
     * The same question, answered as server-sent events: "delta" events with
     * text as it is written, "done" with the saved message, then "image" if a
     * picture was found. Checks run first, so problems still come back as JSON.
     */
    @PostMapping(value = "/study/{uuid}/ask/stream", produces = "text/event-stream")
    public void studyAskStream(
            @RequestHeader("X-User-Id") Long userId,
            @RequestHeader(value = "X-User-Role", required = false) String role,
            @PathVariable String uuid,
            @RequestBody AiRequests.StudyAsk body,
            jakarta.servlet.http.HttpServletResponse response) throws java.io.IOException {
        StudyService.PreparedAsk prepared = study.prepareAsk(userId, uuid, body == null ? null : body.question());

        response.setStatus(200);
        response.setContentType("text/event-stream");
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Cache-Control", "no-cache, no-transform");
        response.setHeader("X-Accel-Buffering", "no");
        java.io.PrintWriter out = response.getWriter();
        SseWriter sse = new SseWriter(out, response);
        sse.send("start", Map.of());
        try {
            study.streamAnswer(userId, role, prepared, new StudyService.ChatSink() {
                public void delta(String text) { sse.send("delta", Map.of("t", text)); }
                public void done(Map<String, Object> message) { sse.send("done", message); }
                public void image(Long messageId, Map<String, Object> image) {
                    sse.send("image", Map.of("id", messageId, "image", image));
                }
            });
            sse.send("end", Map.of());
        } catch (com.quizmaster.ai.gemini.GeminiClient.StreamCancelled e) {
            // the student pressed Stop or left the page: nothing to send
        } catch (com.quizmaster.ai.exception.AiException e) {
            sse.trySend("error", Map.of("status", e.getStatus().value(), "message", e.getMessage()));
        } catch (RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger(StudentAiController.class).error("Study stream failed", e);
            sse.trySend("error", Map.of("status", 500, "message", "Something went wrong. Try again."));
        }
    }

    /** Writes SSE frames and flushes each one; a failed write means the client has gone. */
    private static final class SseWriter {
        private static final tools.jackson.databind.json.JsonMapper JSON = tools.jackson.databind.json.JsonMapper.builder().build();
        private final java.io.PrintWriter out;
        private final jakarta.servlet.http.HttpServletResponse response;

        SseWriter(java.io.PrintWriter out, jakarta.servlet.http.HttpServletResponse response) {
            this.out = out;
            this.response = response;
        }

        void send(String event, Object data) {
            out.write("event: " + event + "\ndata: " + JSON.writeValueAsString(data) + "\n\n");
            out.flush();
            try {
                response.flushBuffer();
            } catch (java.io.IOException e) {
                throw new com.quizmaster.ai.gemini.GeminiClient.StreamCancelled();
            }
            if (out.checkError()) throw new com.quizmaster.ai.gemini.GeminiClient.StreamCancelled();
        }

        void trySend(String event, Object data) {
            try {
                send(event, data);
            } catch (RuntimeException ignored) {
                // client already gone
            }
        }
    }

    @PostMapping("/study/{uuid}/practice")
    public ResponseEntity<ApiResponse<Map<String, Object>>> studyPractice(
            @RequestHeader("X-User-Id") Long userId,
            @RequestHeader(value = "X-User-Role", required = false) String role,
            @PathVariable String uuid,
            @RequestBody(required = false) AiRequests.StudyPractice body) {
        int count = body == null || body.count() == null ? 5 : body.count();
        return ResponseEntity.ok(ApiResponse.success("Practice quiz ready",
                study.practice(userId, role, uuid, body == null ? null : body.topic(), count,
                        body == null ? null : body.difficulty())));
    }

    @DeleteMapping("/study/{uuid}/messages")
    public ResponseEntity<ApiResponse<Void>> studyClearChat(@RequestHeader("X-User-Id") Long userId,
                                                            @PathVariable String uuid) {
        study.clearChat(userId, uuid);
        return ResponseEntity.ok(ApiResponse.success("Chat cleared", null));
    }

    @DeleteMapping("/study/{uuid}")
    public ResponseEntity<ApiResponse<Void>> studyDelete(@RequestHeader("X-User-Id") Long userId,
                                                         @PathVariable String uuid) {
        study.delete(userId, uuid);
        return ResponseEntity.ok(ApiResponse.success("Deleted", null));
    }
}
