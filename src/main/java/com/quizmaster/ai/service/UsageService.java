package com.quizmaster.ai.service;

import com.quizmaster.ai.entity.AiUsage;
import com.quizmaster.ai.exception.AiException;
import com.quizmaster.ai.gemini.GeminiClient;
import com.quizmaster.ai.repository.AiUsageRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Daily limits and the usage log. Every AI call goes through {@link #run},
 * which checks the user's remaining quota, makes the call and records it.
 */
@Service
@RequiredArgsConstructor
public class UsageService {

    public static final List<String> STUDENT_HELP = List.of("EXPLAIN", "SUMMARY");
    public static final List<String> STUDENT_PRACTICE = List.of("PRACTICE_PROMPT", "PRACTICE_FILE", "PRACTICE_WEAK_SPOTS");
    public static final List<String> STUDY_UPLOAD = List.of("STUDY_UPLOAD");
    public static final List<String> STUDY_CHAT = List.of("STUDY_CHAT");
    public static final List<String> ADMIN = List.of("GENERATE_QUESTIONS", "WRITE_EXPLANATION", "WRITE_HINT",
            "SUGGEST_GRADE", "QUALITY_CHECK");

    private final AiUsageRepository usageRepository;
    private final GeminiClient gemini;

    @Value("${app.ai.limits.student-daily:20}")
    private int studentDaily;

    @Value("${app.ai.limits.student-practice-daily:5}")
    private int studentPracticeDaily;

    @Value("${app.ai.limits.study-uploads-daily:5}")
    private int studyUploadsDaily;

    @Value("${app.ai.limits.study-chat-daily:30}")
    private int studyChatDaily;

    @Value("${app.ai.limits.admin-daily:100}")
    private int adminDaily;

    public GeminiClient.Result run(Long userId, String role, String feature, Supplier<GeminiClient.Result> call) {
        if (userId == null) {
            throw new AiException(HttpStatus.UNAUTHORIZED, "Sign in again to use AI features.");
        }
        List<String> group = groupOf(feature);
        int limit = limitOf(group);
        long used = usedToday(userId, group);
        if (used >= limit) {
            String msg;
            if (group == STUDENT_PRACTICE) msg = "You've made " + limit + " practice quizzes today. You can make more tomorrow.";
            else if (group == STUDY_UPLOAD) msg = "You've added " + limit + " documents today. You can add more tomorrow.";
            else if (group == STUDY_CHAT) msg = "You've asked " + limit + " questions about your notes today. You can ask more tomorrow.";
            else msg = "You've reached today's AI limit (" + limit + "). It resets tomorrow.";
            throw new AiException(HttpStatus.TOO_MANY_REQUESTS, msg);
        }
        try {
            GeminiClient.Result result = call.get();
            record(userId, role, feature, true, result.inputTokens(), result.outputTokens());
            return result;
        } catch (RuntimeException e) {
            record(userId, role, feature, false, 0, 0);
            throw e;
        }
    }

    public Map<String, Object> status(Long userId, boolean admin) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("configured", gemini.isConfigured());
        m.put("model", gemini.model());
        if (admin) {
            m.put("remainingToday", Math.max(0, adminDaily - usedToday(userId, ADMIN)));
        } else {
            m.put("remainingToday", Math.max(0, studentDaily - usedToday(userId, STUDENT_HELP)));
            m.put("practiceRemainingToday", Math.max(0, studentPracticeDaily - usedToday(userId, STUDENT_PRACTICE)));
            m.put("studyUploadsRemainingToday", Math.max(0, studyUploadsDaily - usedToday(userId, STUDY_UPLOAD)));
            m.put("studyChatRemainingToday", Math.max(0, studyChatDaily - usedToday(userId, STUDY_CHAT)));
            m.put("studyUploadsDailyLimit", studyUploadsDaily);
            m.put("studyChatDailyLimit", studyChatDaily);
        }
        return m;
    }

    private void record(Long userId, String role, String feature, boolean success, int in, int out) {
        usageRepository.save(AiUsage.builder()
                .userId(userId).role(role).feature(feature).success(success)
                .inputTokens(in).outputTokens(out)
                .build());
    }

    private long usedToday(Long userId, List<String> group) {
        Instant startOfDay = Instant.now().truncatedTo(ChronoUnit.DAYS);
        return usageRepository.countByUserIdAndFeatureInAndSuccessTrueAndCreatedAtAfter(userId, group, startOfDay);
    }

    private static List<String> groupOf(String feature) {
        if (STUDENT_PRACTICE.contains(feature)) return STUDENT_PRACTICE;
        if (STUDENT_HELP.contains(feature)) return STUDENT_HELP;
        if (STUDY_UPLOAD.contains(feature)) return STUDY_UPLOAD;
        if (STUDY_CHAT.contains(feature)) return STUDY_CHAT;
        return ADMIN;
    }

    private int limitOf(List<String> group) {
        if (group == STUDENT_PRACTICE) return studentPracticeDaily;
        if (group == STUDENT_HELP) return studentDaily;
        if (group == STUDY_UPLOAD) return studyUploadsDaily;
        if (group == STUDY_CHAT) return studyChatDaily;
        return adminDaily;
    }
}
