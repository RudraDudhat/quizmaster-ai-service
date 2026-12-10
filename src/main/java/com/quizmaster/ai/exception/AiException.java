package com.quizmaster.ai.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/** An error with a message written for the person using the app. */
@Getter
public class AiException extends RuntimeException {
    private final HttpStatus status;

    public AiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }
}
