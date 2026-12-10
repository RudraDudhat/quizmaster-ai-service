package com.quizmaster.ai.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Finds a real, freely licensed picture on Wikimedia Commons for a short
 * search phrase the AI suggests. The AI never supplies image URLs itself
 * (they'd often be made up); we only show images that exist, from one
 * trusted host, with their credit and licence.
 */
@Component
@Slf4j
public class ImageLookup {

    private static final Pattern TAGS = Pattern.compile("<[^>]+>");
    private static final Set<String> MIME = Set.of("image/jpeg", "image/png", "image/svg+xml", "image/gif", "image/webp");
    /** Words that should never lead to an image in a study chat. */
    private static final Pattern BLOCKED = Pattern.compile(
            "(?i)\\b(nude|naked|sex|porn|erotic|gore|corpse|dead body|execution|beheading|torture|suicide|self[- ]harm|weapon|gun|rifle|bomb|drugs?)\\b");

    private final JsonMapper json = JsonMapper.builder().build();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NORMAL).build();

    @Value("${app.ai.images.enabled:true}")
    private boolean enabled;

    @Value("${app.ai.images.api-url:https://commons.wikimedia.org/w/api.php}")
    private String apiUrl;

    /** {url, pageUrl, title, credit, license} or empty when nothing suitable is found. */
    @SuppressWarnings("unchecked")
    public Optional<Map<String, Object>> find(String query) {
        if (!enabled || query == null) return Optional.empty();
        String q = query.strip();
        if (q.isEmpty() || q.length() > 80 || BLOCKED.matcher(q).find()) return Optional.empty();
        try {
            String url = apiUrl + "?action=query&format=json&formatversion=2"
                    + "&generator=search&gsrnamespace=6&gsrlimit=8"
                    + "&gsrsearch=" + URLEncoder.encode(q + " filetype:bitmap|drawing", StandardCharsets.UTF_8)
                    + "&prop=imageinfo&iiprop=url%7Cmime%7Csize%7Cextmetadata&iiurlwidth=800"
                    + "&iiextmetadatafilter=LicenseShortName%7CArtist%7CObjectName%7CRestrictions";
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(6))
                    .header("User-Agent", "QuizMasterPro/1.0 (study assistant; educational images)")
                    .GET().build();
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) return Optional.empty();
            Map<String, Object> body = json.readValue(resp.body(), Map.class);
            if (!(body.get("query") instanceof Map<?, ?> query0) || !(query0.get("pages") instanceof List<?> pages)) {
                return Optional.empty();
            }
            // search results come back unordered; "index" holds the rank
            List<Map<String, Object>> sorted = new ArrayList<>();
            for (Object p : pages) if (p instanceof Map<?, ?> m) sorted.add((Map<String, Object>) m);
            sorted.sort(Comparator.comparingInt(m -> m.get("index") instanceof Number n ? n.intValue() : 999));

            for (Map<String, Object> page : sorted) {
                String title = String.valueOf(page.get("title"));
                if (BLOCKED.matcher(title).find()) continue;
                if (!(page.get("imageinfo") instanceof List<?> infos) || infos.isEmpty()) continue;
                Map<String, Object> info = (Map<String, Object>) infos.get(0);
                if (!MIME.contains(String.valueOf(info.get("mime")))) continue;
                int width = info.get("width") instanceof Number n ? n.intValue() : 0;
                if (width > 0 && width < 200) continue; // icons and tiny thumbnails
                String thumb = String.valueOf(info.getOrDefault("thumburl", info.get("url")));
                if (!thumb.startsWith("https://upload.wikimedia.org/")) continue;

                Map<String, Object> meta = info.get("extmetadata") instanceof Map<?, ?> em ? (Map<String, Object>) em : Map.of();
                if (!value(meta, "Restrictions").isBlank()) continue;
                Map<String, Object> out = new LinkedHashMap<>();
                out.put("url", thumb);
                out.put("pageUrl", String.valueOf(info.getOrDefault("descriptionurl", "")));
                String name = value(meta, "ObjectName");
                out.put("title", Maps.clip(name.isBlank() ? title.replaceFirst("^File:", "").replaceFirst("\\.[A-Za-z0-9]+$", "") : name, 200));
                out.put("credit", Maps.clip(value(meta, "Artist"), 150));
                out.put("license", Maps.clip(value(meta, "LicenseShortName"), 60));
                return Optional.of(out);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            log.debug("Image lookup failed for '{}': {}", q, e.getMessage());
        }
        return Optional.empty();
    }

    @SuppressWarnings("unchecked")
    private static String value(Map<String, Object> meta, String key) {
        if (!(meta.get(key) instanceof Map<?, ?> m)) return "";
        String raw = String.valueOf(((Map<String, Object>) m).getOrDefault("value", ""));
        return TAGS.matcher(raw).replaceAll("").replace("&amp;", "&").replaceAll("\\s+", " ").strip();
    }
}
