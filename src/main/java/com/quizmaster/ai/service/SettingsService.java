package com.quizmaster.ai.service;

import com.quizmaster.ai.entity.AiSettings;
import com.quizmaster.ai.exception.AiException;
import com.quizmaster.ai.repository.AiSettingsRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SettingsService {

    private static final long ID = 1L;
    private final AiSettingsRepository repository;

    @Transactional
    public AiSettings get() {
        return repository.findById(ID).orElseGet(() ->
                repository.save(AiSettings.builder().id(ID).studentFeaturesEnabled(true).build()));
    }

    @Transactional
    public AiSettings setStudentFeaturesEnabled(boolean enabled) {
        AiSettings s = get();
        s.setStudentFeaturesEnabled(enabled);
        return repository.save(s);
    }

    public void requireStudentFeatures() {
        if (!Boolean.TRUE.equals(get().getStudentFeaturesEnabled())) {
            throw new AiException(HttpStatus.FORBIDDEN, "AI study tools are turned off by your instructor.");
        }
    }
}
