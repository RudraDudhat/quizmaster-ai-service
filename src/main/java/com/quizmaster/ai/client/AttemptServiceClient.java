package com.quizmaster.ai.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Map;

/**
 * attempt-service internal API (Eureka + Feign, never through the gateway).
 * Returns the same review a student sees, and only for their own submitted
 * attempt, so AI help can never be used on a quiz still in progress.
 */
@FeignClient(name = "quizmaster-attempt-service", path = "/api/internal")
public interface AttemptServiceClient {

    @GetMapping("/attempts/{attemptUuid}/review")
    Map<String, Object> getStudentReview(@PathVariable("attemptUuid") String attemptUuid,
                                         @RequestParam("studentUserId") Long studentUserId);

    /** {"active": true} while the student is taking a quiz. */
    @GetMapping("/attempts/active")
    Map<String, Object> activeAttempt(@RequestParam("studentUserId") Long studentUserId);
}
