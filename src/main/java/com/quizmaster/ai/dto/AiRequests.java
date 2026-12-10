package com.quizmaster.ai.dto;

import java.util.List;

/** JSON request bodies. Kept together: each is small. */
public final class AiRequests {
    private AiRequests() {}

    public record OptionIn(String text, Boolean isCorrect) {}

    /** Admin: write an explanation or a hint for one question. what = "explanation" | "hint". */
    public record WriteHelp(String questionText, String questionType, List<OptionIn> options,
                            String correctAnswer, String what) {}

    /** Admin: suggest marks for one essay answer. */
    public record SuggestGrade(String questionText, Double maxMarks, String guide, String answer) {}

    public record QuestionStat(String questionText, Integer correctCount, Integer wrongCount,
                               Integer skippedCount, Double accuracyRate) {}

    /** Admin: review a quiz's questions using how students answered them. */
    public record QualityCheck(String quizTitle, List<QuestionStat> questions) {}

    public record Settings(Boolean studentFeaturesEnabled) {}

    public record Score(Integer score, Integer total) {}

    public record Report(Integer questionIndex, String reason) {}

    public record StudyAsk(String question) {}

    public record StudyPractice(String topic, Integer count, String difficulty) {}
}
