package com.quizmaster.ai.service;

import com.quizmaster.ai.exception.AiException;
import com.quizmaster.ai.gemini.GeminiClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;

/**
 * Turns an uploaded file into a Gemini input part. The file is read in
 * memory for this one request and never stored.
 */
@Component
public class DocumentInput {

    private static final int MAX_TEXT_CHARS = 400_000;

    @Value("${app.ai.limits.max-upload-mb:15}")
    private int maxUploadMb;

    public boolean present(MultipartFile file) {
        return file != null && !file.isEmpty();
    }

    /** Checks size and type for the Files API and returns the MIME type to upload with. */
    public String uploadMime(MultipartFile file) {
        if (file.getSize() > (long) maxUploadMb * 1024 * 1024) {
            throw new AiException(HttpStatus.PAYLOAD_TOO_LARGE, "That file is too large. Upload a file under " + maxUploadMb + " MB.");
        }
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
        String type = file.getContentType() == null ? "" : file.getContentType().toLowerCase(Locale.ROOT);
        if (type.equals("application/pdf") || name.endsWith(".pdf")) return "application/pdf";
        if (name.endsWith(".md") || name.endsWith(".markdown")) return "text/markdown";
        if (type.startsWith("text/") || name.endsWith(".txt")) return "text/plain";
        throw new AiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Upload a PDF, or a .txt or .md file.");
    }

    public Map<String, Object> toPart(MultipartFile file) {
        if (file.getSize() > (long) maxUploadMb * 1024 * 1024) {
            throw new AiException(HttpStatus.PAYLOAD_TOO_LARGE, "That file is too large. Upload a file under " + maxUploadMb + " MB.");
        }
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
        String type = file.getContentType() == null ? "" : file.getContentType().toLowerCase(Locale.ROOT);
        try {
            byte[] bytes = file.getBytes();
            if (type.equals("application/pdf") || name.endsWith(".pdf")) {
                return GeminiClient.filePart("application/pdf", bytes);
            }
            if (type.startsWith("text/") || name.endsWith(".txt") || name.endsWith(".md") || name.endsWith(".markdown")) {
                String text = new String(bytes, StandardCharsets.UTF_8);
                if (text.length() > MAX_TEXT_CHARS) text = text.substring(0, MAX_TEXT_CHARS);
                return GeminiClient.textPart("STUDY MATERIAL (" + file.getOriginalFilename() + "):\n" + text);
            }
        } catch (java.io.IOException e) {
            throw new AiException(HttpStatus.BAD_REQUEST, "That file couldn't be read. Try uploading it again.");
        }
        throw new AiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Upload a PDF, or a .txt or .md file.");
    }
}
