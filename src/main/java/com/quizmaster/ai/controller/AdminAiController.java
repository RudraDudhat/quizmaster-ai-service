package com.quizmaster.ai.controller;

import com.quizmaster.ai.dto.AiRequests;
import com.quizmaster.ai.dto.ApiResponse;
import com.quizmaster.ai.entity.AiSettings;
import com.quizmaster.ai.service.AdminAiService;
import com.quizmaster.ai.service.SettingsService;
import com.quizmaster.ai.service.UsageService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin/ai")
@PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
@RequiredArgsConstructor
public class AdminAiController {

    private final AdminAiService adminAi;
    private final SettingsService settings;
    private final UsageService usage;

    @GetMapping("/status")
    public ResponseEntity<ApiResponse<Map<String, Object>>> status(@RequestHeader("X-User-Id") Long userId) {
        Map<String, Object> s = new java.util.LinkedHashMap<>(usage.status(userId, true));
        s.put("studentFeaturesEnabled", settings.get().getStudentFeaturesEnabled());
        return ResponseEntity.ok(ApiResponse.success("AI status", s));
    }

    /** A1: draft questions from a topic and/or uploaded material. Nothing is saved. */
    @PostMapping(value = "/questions/generate", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<Map<String, Object>>> generate(
            @RequestHeader("X-User-Id") Long userId,
            @RequestHeader(value = "X-User-Role", required = false) String role,
            @RequestParam(value = "topic", required = false) String topic,
            @RequestParam(value = "count", defaultValue = "5") int count,
            @RequestParam(value = "difficulty", defaultValue = "MEDIUM") String difficulty,
            @RequestParam(value = "types", required = false) List<String> types,
            @RequestParam(value = "totalMarks", required = false) Double totalMarks,
            @RequestParam(value = "perQuestionTime", defaultValue = "false") boolean perQuestionTime,
            @RequestParam(value = "timeBudgetSeconds", required = false) Integer timeBudgetSeconds,
            @RequestPart(value = "file", required = false) MultipartFile file) {
        return ResponseEntity.ok(ApiResponse.success("Questions drafted",
                adminAi.generateQuestions(userId, role, topic, count, difficulty, types, file,
                        new AdminAiService.Plan(totalMarks, perQuestionTime, timeBudgetSeconds))));
    }

    /** A4 / S5: write an explanation or a hint for a question being edited. */
    @PostMapping("/questions/write")
    public ResponseEntity<ApiResponse<Map<String, Object>>> write(
            @RequestHeader("X-User-Id") Long userId,
            @RequestHeader(value = "X-User-Role", required = false) String role,
            @RequestBody AiRequests.WriteHelp body) {
        return ResponseEntity.ok(ApiResponse.success("Written", adminAi.writeHelp(userId, role, body)));
    }

    /** A2: suggested marks + note for one essay. The admin decides. */
    @PostMapping("/essays/suggest-grade")
    public ResponseEntity<ApiResponse<Map<String, Object>>> suggestGrade(
            @RequestHeader("X-User-Id") Long userId,
            @RequestHeader(value = "X-User-Role", required = false) String role,
            @RequestBody AiRequests.SuggestGrade body) {
        return ResponseEntity.ok(ApiResponse.success("Suggestion ready", adminAi.suggestGrade(userId, role, body)));
    }

    /** A3: flag questions that look broken, using how students answered. */
    @PostMapping("/quizzes/quality-check")
    public ResponseEntity<ApiResponse<Map<String, Object>>> qualityCheck(
            @RequestHeader("X-User-Id") Long userId,
            @RequestHeader(value = "X-User-Role", required = false) String role,
            @RequestBody AiRequests.QualityCheck body) {
        return ResponseEntity.ok(ApiResponse.success("Checked", adminAi.qualityCheck(userId, role, body)));
    }

    @GetMapping("/settings")
    public ResponseEntity<ApiResponse<AiSettings>> getSettings() {
        return ResponseEntity.ok(ApiResponse.success("AI settings", settings.get()));
    }

    @PutMapping("/settings")
    public ResponseEntity<ApiResponse<AiSettings>> updateSettings(@RequestBody AiRequests.Settings body) {
        boolean enabled = body == null || !Boolean.FALSE.equals(body.studentFeaturesEnabled());
        return ResponseEntity.ok(ApiResponse.success("AI settings saved", settings.setStudentFeaturesEnabled(enabled)));
    }
}
