package com.quizmaster.ai.gemini;

import com.quizmaster.ai.exception.AiException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.*;

/**
 * Minimal Gemini REST client (generateContent). Every call asks for JSON
 * matching a schema. The API key comes from GEMINI_API_KEY and stays on the
 * server. Errors are turned into messages a user can act on.
 */
@Component
@Slf4j
public class GeminiClient {

    private final JsonMapper json = JsonMapper.builder().build();
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .build();

    @Value("${app.ai.gemini.api-key:}")
    private String apiKey;

    @Value("${app.ai.gemini.model:gemini-flash-latest}")
    private String model;

    @Value("${app.ai.gemini.base-url:https://generativelanguage.googleapis.com/v1beta}")
    private String baseUrl;

    @Value("${app.ai.gemini.timeout-seconds:90}")
    private int timeoutSeconds;

    /** Model for the study chat; empty = the main model. A Flash-Lite model answers faster. */
    @Value("${app.ai.gemini.chat-model:}")
    private String chatModel;

    /** Thinking for the study chat: off (fastest), low, or default (the model decides). */
    @Value("${app.ai.gemini.chat-thinking:off}")
    private String chatThinking;

    /**
     * Which thinking setting this model accepts. Gemini 2.5 takes a budget (0 = off);
     * newer models take a level. Learned from the first 400 and remembered.
     */
    private final java.util.concurrent.atomic.AtomicInteger thinkingStyle = new java.util.concurrent.atomic.AtomicInteger(0);

    /** The JSON Gemini returned, plus token counts for the usage log. */
    public record Result(Map<String, Object> data, int inputTokens, int outputTokens) {}

    public boolean isConfigured() {
        return apiKey != null && !apiKey.isBlank();
    }

    public String model() {
        return model;
    }

    public static Map<String, Object> textPart(String text) {
        return Map.of("text", text);
    }

    /** A file already uploaded with {@link #uploadFile}; Gemini keeps it for about 48 hours. */
    public record UploadedFile(String name, String uri, String mimeType, java.time.Instant expiresAt) {}

    public static Map<String, Object> fileRefPart(String mimeType, String uri) {
        return Map.of("fileData", Map.of("mimeType", mimeType, "fileUri", uri));
    }

    public static Map<String, Object> filePart(String mimeType, byte[] bytes) {
        return Map.of("inlineData", Map.of(
                "mimeType", mimeType,
                "data", Base64.getEncoder().encodeToString(bytes)));
    }

    public Result generateJson(String systemInstruction, List<Map<String, Object>> parts,
                               Map<String, Object> responseSchema, double temperature, int maxOutputTokens) {
        if (!isConfigured()) {
            throw new AiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "AI isn't set up yet. An admin needs to add a Gemini API key (GEMINI_API_KEY).");
        }

        Map<String, Object> generationConfig = new LinkedHashMap<>();
        generationConfig.put("responseMimeType", "application/json");
        generationConfig.put("responseSchema", responseSchema);
        generationConfig.put("temperature", temperature);
        generationConfig.put("maxOutputTokens", maxOutputTokens);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("systemInstruction", Map.of("parts", List.of(textPart(systemInstruction))));
        body.put("contents", List.of(Map.of("role", "user", "parts", parts)));
        body.put("generationConfig", generationConfig);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/models/" + model + ":generateContent"))
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .header("Content-Type", "application/json")
                .header("x-goog-api-key", apiKey)
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)))
                .build();

        HttpResponse<String> response;
        try {
            response = http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (HttpTimeoutException e) {
            throw new AiException(HttpStatus.GATEWAY_TIMEOUT, "The AI took too long to answer. Try again.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AiException(HttpStatus.SERVICE_UNAVAILABLE, "The AI request was interrupted. Try again.");
        } catch (Exception e) {
            log.warn("Gemini call failed: {}", e.getMessage());
            throw new AiException(HttpStatus.BAD_GATEWAY, "Couldn't reach the AI service. Try again in a moment.");
        }

        int status = response.statusCode();
        if (status != 200) {
            throw fail(status, response.body());
        }
        return parse(response.body());
    }

    // ─── Streaming text (study chat) ────────────────────

    /** Text deltas as they arrive, then the whole text and token counts. */
    public record StreamResult(String text, String finishReason, int inputTokens, int outputTokens) {}

    /** Thrown inside onDelta to stop reading (the student pressed Stop or left). */
    public static class StreamCancelled extends RuntimeException {
        public StreamCancelled() { super("cancelled", null, false, false); }
    }

    public String chatModel() {
        return chatModel == null || chatModel.isBlank() ? model : chatModel;
    }

    /**
     * streamGenerateContent with server-sent events: calls onDelta with each
     * piece of text as Gemini writes it. Thinking is turned down for speed.
     */
    @SuppressWarnings("unchecked")
    public StreamResult streamText(String systemInstruction, List<Map<String, Object>> parts, double temperature,
                                   int maxOutputTokens, java.util.function.Consumer<String> onDelta) {
        requireKey();
        String useModel = chatModel();
        for (int attempt = 0; attempt < 3; attempt++) {
            int style = thinkingStyle.get();
            Map<String, Object> generationConfig = new LinkedHashMap<>();
            generationConfig.put("temperature", temperature);
            generationConfig.put("maxOutputTokens", maxOutputTokens);
            Map<String, Object> thinking = thinkingConfig(style);
            if (thinking != null) generationConfig.put("thinkingConfig", thinking);

            Map<String, Object> body = new LinkedHashMap<>();
            body.put("systemInstruction", Map.of("parts", List.of(textPart(systemInstruction))));
            body.put("contents", List.of(Map.of("role", "user", "parts", parts)));
            body.put("generationConfig", generationConfig);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/models/" + useModel + ":streamGenerateContent?alt=sse"))
                    .timeout(Duration.ofSeconds(timeoutSeconds))
                    .header("Content-Type", "application/json")
                    .header("x-goog-api-key", apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)))
                    .build();

            HttpResponse<java.util.stream.Stream<String>> response;
            try {
                response = http.send(request, HttpResponse.BodyHandlers.ofLines());
            } catch (HttpTimeoutException e) {
                throw new AiException(HttpStatus.GATEWAY_TIMEOUT, "The AI took too long to answer. Try again.");
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new AiException(HttpStatus.SERVICE_UNAVAILABLE, "The AI request was interrupted. Try again.");
            } catch (Exception e) {
                log.warn("Gemini stream failed: {}", e.getMessage());
                throw new AiException(HttpStatus.BAD_GATEWAY, "Couldn't reach the AI service. Try again in a moment.");
            }

            if (response.statusCode() != 200) {
                String err;
                try (var lines = response.body()) {
                    err = String.join("\n", lines.limit(200).toList());
                }
                // this model doesn't accept that thinking setting: try the next style
                if (response.statusCode() == 400 && thinking != null && err.toLowerCase(Locale.ROOT).contains("thinking")) {
                    thinkingStyle.compareAndSet(style, style + 1);
                    continue;
                }
                throw fail(response.statusCode(), err);
            }

            StringBuilder text = new StringBuilder();
            String finish = null;
            int in = 0, out = 0;
            try (var lines = response.body()) {
                var it = lines.iterator();
                while (it.hasNext()) {
                    String line = it.next();
                    if (!line.startsWith("data:")) continue;
                    String data = line.substring(5).trim();
                    if (data.isEmpty() || "[DONE]".equals(data)) continue;
                    Map<String, Object> chunk;
                    try {
                        chunk = json.readValue(data, Map.class);
                    } catch (RuntimeException e) {
                        continue;
                    }
                    if (chunk.get("promptFeedback") instanceof Map<?, ?> fb && fb.get("blockReason") != null) {
                        throw new AiException(HttpStatus.UNPROCESSABLE_ENTITY, "The AI declined this request. Try different wording.");
                    }
                    if (chunk.get("usageMetadata") instanceof Map<?, ?> usage) {
                        in = toInt(usage.get("promptTokenCount"));
                        out = toInt(usage.get("candidatesTokenCount"));
                    }
                    if (!(chunk.get("candidates") instanceof List<?> cands) || cands.isEmpty()) continue;
                    Map<String, Object> first = (Map<String, Object>) cands.get(0);
                    if (first.get("finishReason") != null) finish = String.valueOf(first.get("finishReason"));
                    if (first.get("content") instanceof Map<?, ?> content && content.get("parts") instanceof List<?> ps) {
                        for (Object p : ps) {
                            if (p instanceof Map<?, ?> part && part.get("text") != null && !Boolean.TRUE.equals(part.get("thought"))) {
                                String delta = String.valueOf(part.get("text"));
                                text.append(delta);
                                onDelta.accept(delta);
                            }
                        }
                    }
                }
            } catch (AiException | StreamCancelled e) {
                throw e;
            } catch (RuntimeException e) {
                if (e.getCause() instanceof HttpTimeoutException) {
                    throw new AiException(HttpStatus.GATEWAY_TIMEOUT, "The AI took too long to answer. Try again.");
                }
                log.warn("Gemini stream broke: {}", e.getMessage());
                throw new AiException(HttpStatus.BAD_GATEWAY, "The answer was cut off. Try again.");
            }
            if (("SAFETY".equals(finish) || "PROHIBITED_CONTENT".equals(finish) || "BLOCKLIST".equals(finish)) && text.isEmpty()) {
                throw new AiException(HttpStatus.UNPROCESSABLE_ENTITY, "The AI declined this request. Try different wording.");
            }
            if (text.isEmpty()) {
                throw new AiException(HttpStatus.BAD_GATEWAY, "The AI didn't return an answer. Try again.");
            }
            return new StreamResult(text.toString(), finish, in, out);
        }
        throw new AiException(HttpStatus.BAD_GATEWAY, "The AI service had a problem. Try again in a moment.");
    }

    /** style 0: budget 0 (Gemini 2.5), 1: level (newer models), 2+: no setting. */
    private Map<String, Object> thinkingConfig(int style) {
        String mode = chatThinking == null ? "off" : chatThinking.trim().toLowerCase(Locale.ROOT);
        if ("default".equals(mode) || style >= 2) return null;
        if (style == 0) return Map.of("thinkingBudget", "low".equals(mode) ? 512 : 0);
        return Map.of("thinkingLevel", "low".equals(mode) ? "low" : "minimal");
    }

    // ─── Files API (documents a student studies from) ───

    private String uploadBase() {
        // https://…/v1beta  ->  https://…/upload/v1beta
        int i = baseUrl.indexOf("/v1");
        return i < 0 ? baseUrl : baseUrl.substring(0, i) + "/upload" + baseUrl.substring(i);
    }

    /**
     * Upload a document once (resumable protocol), wait until Gemini has
     * processed it, and return a reference that later calls can point to
     * instead of re-sending the bytes.
     */
    @SuppressWarnings("unchecked")
    public UploadedFile uploadFile(byte[] bytes, String mimeType, String displayName) {
        requireKey();
        try {
            HttpRequest start = HttpRequest.newBuilder()
                    .uri(URI.create(uploadBase() + "/files"))
                    .timeout(Duration.ofSeconds(30))
                    .header("x-goog-api-key", apiKey)
                    .header("X-Goog-Upload-Protocol", "resumable")
                    .header("X-Goog-Upload-Command", "start")
                    .header("X-Goog-Upload-Header-Content-Length", String.valueOf(bytes.length))
                    .header("X-Goog-Upload-Header-Content-Type", mimeType)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(
                            Map.of("file", Map.of("display_name", displayName == null ? "document" : displayName)))))
                    .build();
            HttpResponse<String> started = http.send(start, HttpResponse.BodyHandlers.ofString());
            if (started.statusCode() != 200) throw fail(started.statusCode(), started.body());
            String uploadUrl = started.headers().firstValue("x-goog-upload-url").orElseThrow(() ->
                    new AiException(HttpStatus.BAD_GATEWAY, "Couldn't upload the file to the AI service. Try again."));

            HttpRequest send = HttpRequest.newBuilder()
                    .uri(URI.create(uploadUrl))
                    .timeout(Duration.ofSeconds(timeoutSeconds))
                    .header("X-Goog-Upload-Offset", "0")
                    .header("X-Goog-Upload-Command", "upload, finalize")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(bytes))
                    .build();
            HttpResponse<String> sent = http.send(send, HttpResponse.BodyHandlers.ofString());
            if (sent.statusCode() != 200) throw fail(sent.statusCode(), sent.body());
            Map<String, Object> file = (Map<String, Object>) json.readValue(sent.body(), Map.class).get("file");
            if (file == null) throw new AiException(HttpStatus.BAD_GATEWAY, "Couldn't upload the file to the AI service. Try again.");

            // PDFs are processed for a few seconds before they can be used
            String name = String.valueOf(file.get("name"));
            for (int i = 0; i < 30 && "PROCESSING".equals(String.valueOf(file.get("state"))); i++) {
                Thread.sleep(2000);
                HttpRequest get = HttpRequest.newBuilder()
                        .uri(URI.create(baseUrl + "/" + name))
                        .timeout(Duration.ofSeconds(20))
                        .header("x-goog-api-key", apiKey)
                        .GET().build();
                HttpResponse<String> polled = http.send(get, HttpResponse.BodyHandlers.ofString());
                if (polled.statusCode() != 200) throw fail(polled.statusCode(), polled.body());
                file = json.readValue(polled.body(), Map.class);
            }
            String state = String.valueOf(file.get("state"));
            if ("FAILED".equals(state)) {
                throw new AiException(HttpStatus.UNPROCESSABLE_ENTITY, "The AI couldn't read this file. Try a different PDF or a text file.");
            }
            if (!"ACTIVE".equals(state)) {
                throw new AiException(HttpStatus.GATEWAY_TIMEOUT, "The AI took too long to read this file. Try again.");
            }
            java.time.Instant expires;
            try {
                expires = java.time.Instant.parse(String.valueOf(file.get("expirationTime")));
            } catch (RuntimeException e) {
                expires = java.time.Instant.now().plus(Duration.ofHours(47));
            }
            return new UploadedFile(name, String.valueOf(file.get("uri")),
                    file.get("mimeType") == null ? mimeType : String.valueOf(file.get("mimeType")), expires);
        } catch (AiException e) {
            throw e;
        } catch (HttpTimeoutException e) {
            throw new AiException(HttpStatus.GATEWAY_TIMEOUT, "Uploading the file took too long. Try a smaller file.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AiException(HttpStatus.SERVICE_UNAVAILABLE, "The upload was interrupted. Try again.");
        } catch (Exception e) {
            log.warn("Gemini file upload failed: {}", e.getMessage());
            throw new AiException(HttpStatus.BAD_GATEWAY, "Couldn't upload the file to the AI service. Try again in a moment.");
        }
    }

    /** Best effort: remove an uploaded file early (it expires on its own anyway). */
    public void deleteFile(String name) {
        if (!isConfigured() || name == null || name.isBlank()) return;
        try {
            HttpRequest del = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/" + name))
                    .timeout(Duration.ofSeconds(15))
                    .header("x-goog-api-key", apiKey)
                    .DELETE().build();
            http.send(del, HttpResponse.BodyHandlers.discarding());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            log.debug("Gemini file delete failed: {}", e.getMessage());
        }
    }

    private void requireKey() {
        if (!isConfigured()) {
            throw new AiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "AI isn't set up yet. An admin needs to add a Gemini API key (GEMINI_API_KEY).");
        }
    }

    @SuppressWarnings("unchecked")
    private Result parse(String raw) {
        Map<String, Object> resp;
        try {
            resp = json.readValue(raw, Map.class);
        } catch (Exception e) {
            throw new AiException(HttpStatus.BAD_GATEWAY, "The AI gave an answer that couldn't be read. Try again.");
        }

        Map<String, Object> feedback = (Map<String, Object>) resp.get("promptFeedback");
        if (feedback != null && feedback.get("blockReason") != null) {
            throw new AiException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "The AI declined this request. Try different wording or material.");
        }

        List<Map<String, Object>> candidates = (List<Map<String, Object>>) resp.get("candidates");
        if (candidates == null || candidates.isEmpty()) {
            throw new AiException(HttpStatus.BAD_GATEWAY, "The AI didn't return an answer. Try again.");
        }
        Map<String, Object> first = candidates.get(0);
        String finish = String.valueOf(first.get("finishReason"));
        if ("SAFETY".equals(finish) || "PROHIBITED_CONTENT".equals(finish) || "BLOCKLIST".equals(finish)) {
            throw new AiException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "The AI declined this request. Try different wording or material.");
        }

        StringBuilder text = new StringBuilder();
        Map<String, Object> content = (Map<String, Object>) first.get("content");
        if (content != null && content.get("parts") instanceof List<?> parts) {
            for (Object p : parts) {
                if (p instanceof Map<?, ?> part && part.get("text") != null && !Boolean.TRUE.equals(part.get("thought"))) {
                    text.append(part.get("text"));
                }
            }
        }
        if ("MAX_TOKENS".equals(finish) && text.isEmpty()) {
            throw new AiException(HttpStatus.BAD_GATEWAY, "The answer was too long for the AI. Ask for fewer questions.");
        }

        Map<String, Object> data;
        try {
            data = json.readValue(stripFences(text.toString()), Map.class);
        } catch (Exception e) {
            log.warn("Gemini JSON unreadable (finish={}): {}", finish, abbreviate(text.toString()));
            throw new AiException(HttpStatus.BAD_GATEWAY, "MAX_TOKENS".equals(finish)
                    ? "The answer was too long for the AI. Ask for fewer questions."
                    : "The AI gave an answer that couldn't be read. Try again.");
        }

        int in = 0, out = 0;
        if (resp.get("usageMetadata") instanceof Map<?, ?> usage) {
            in = toInt(usage.get("promptTokenCount"));
            out = toInt(usage.get("candidatesTokenCount"));
        }
        return new Result(data, in, out);
    }

    private AiException fail(int status, String body) {
        log.warn("Gemini returned {}: {}", status, abbreviate(body));
        return switch (status) {
            case 429 -> new AiException(HttpStatus.TOO_MANY_REQUESTS,
                    "The AI is busy right now (free usage limit reached). Try again in a minute.");
            case 400 -> body != null && body.contains("API key")
                    ? new AiException(HttpStatus.SERVICE_UNAVAILABLE, "The Gemini API key isn't valid. An admin needs to check GEMINI_API_KEY.")
                    : new AiException(HttpStatus.BAD_GATEWAY, "The AI couldn't handle this request. Try shorter text or a smaller file.");
            case 401, 403 -> new AiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "The Gemini API key isn't valid or has no access. An admin needs to check GEMINI_API_KEY.");
            case 404 -> new AiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "The AI model \"" + model + "\" wasn't found. An admin needs to check GEMINI_MODEL.");
            default -> new AiException(HttpStatus.BAD_GATEWAY, "The AI service had a problem. Try again in a moment.");
        };
    }

    private static String stripFences(String s) {
        String t = s.trim();
        if (t.startsWith("```")) {
            int nl = t.indexOf('\n');
            t = nl >= 0 ? t.substring(nl + 1) : t;
            if (t.endsWith("```")) t = t.substring(0, t.length() - 3);
        }
        return t.trim();
    }

    private static int toInt(Object o) {
        return o instanceof Number n ? n.intValue() : 0;
    }

    private static String abbreviate(String s) {
        if (s == null) return "";
        return s.length() > 500 ? s.substring(0, 500) + "…" : s;
    }
}
