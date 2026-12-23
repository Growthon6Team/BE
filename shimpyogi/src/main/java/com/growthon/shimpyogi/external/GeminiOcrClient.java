package com.growthon.shimpyogi.external;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.growthon.shimpyogi.global.error.BusinessException;
import com.growthon.shimpyogi.global.error.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.multipart.MultipartFile;

import java.time.Duration;
import java.util.*;

@Slf4j
@Component
public class GeminiOcrClient {

    private static final String BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models/";

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String apiKey;
    private final String model;

    public GeminiOcrClient(
        ObjectMapper objectMapper,
        @Value("${external.gemini.api-key:}") String apiKey,
        @Value("${external.gemini.model:gemini-3.5-flash-lite}") String model
    ) {
        this.objectMapper = objectMapper;
        this.apiKey = (apiKey == null) ? "" : apiKey.trim();
        this.model = (model == null || model.isBlank()) ? "gemini-3.5-flash-lite" : model.trim();

        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(10));
        this.restClient = RestClient.builder()
            .requestFactory(factory)
            .build();
    }

    public boolean isConfigured() {
        return !apiKey.isEmpty();
    }

    public Optional<String> extractDestination(MultipartFile file, String clovaHint) {
        if (!isConfigured()) {
            return Optional.empty();
        }

        try {
            String base64Data = Base64.getEncoder().encodeToString(file.getBytes());
            String mimeType = resolveMimeType(file);
            String prompt = buildPrompt(clovaHint);

            Map<String, Object> inlineData = new HashMap<>();
            inlineData.put("mime_type", mimeType);
            inlineData.put("data", base64Data);

            var parts = new ArrayList<>();
            parts.add(Map.of("text", prompt));
            parts.add(Map.of("inline_data", inlineData));

            Map<String, Object> destinationSchema = new HashMap<>();
            destinationSchema.put("type", "STRING");
            destinationSchema.put("nullable", true);

            Map<String, Object> responseSchema = new HashMap<>();
            responseSchema.put("type", "OBJECT");
            responseSchema.put("properties", Map.of("destination", destinationSchema));

            Map<String, Object> generationConfig = new HashMap<>();
            generationConfig.put("temperature", 0.0);
            generationConfig.put("responseMimeType", "application/json");
            generationConfig.put("responseSchema", responseSchema);
            if (model.startsWith("gemini-2.5-flash")) {
                generationConfig.put("thinkingConfig", Map.of("thinkingBudget", 0));
            }

            Map<String, Object> body = new HashMap<>();
            body.put("contents", List.of(Map.of("parts", parts)));
            body.put("generationConfig", generationConfig);

            JsonNode root = restClient.post()
                .uri(BASE_URL + model + ":generateContent")
                .header("x-goog-api-key", apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(JsonNode.class);

            if (root == null) {
                return Optional.empty();
            }

            String text = extractTextFromResponse(root);
            if (text.isBlank()) {
                return Optional.empty();
            }

            String destination = parseDestinationJson(text);
            return (destination == null || destination.isBlank())
                ? Optional.empty()
                : Optional.of(destination);
        } catch (Exception e) {
            log.warn("Gemini Vision OCR 호출 실패: {}", e.getMessage());
            throw new BusinessException(ErrorCode.EXTERNAL_API_ERROR);
        }
    }

    private String buildPrompt(String clovaHint) {
        StringBuilder sb = new StringBuilder("""
            당신은 어르신을 위한 길찾기 서비스의 목적지 추출기입니다.
            첨부된 사진(손글씨, 메모지, 인쇄물, 간판, 줄노트 등)에서 지도 검색에 사용할 핵심 목적지 장소명 또는 도로명/지번 주소 하나만 추출하세요.
            규칙:
            1. 날짜, 시간, 약속 문구(예: "내일 오후 2시", "가야함"), 조사(예: "으로", "까지")는 제거하세요.
            2. 줄노트 선에 겹친 글자나 흘려 쓴 손글씨 오타(예: "강남억" -> "강남역")는 문맥상 가장 자연스러운 실제 한국어 지명·장소명으로 교정하세요.
            3. 사진에 장소명이나 주소로 볼 수 있는 글자가 전혀 없으면 destination을 null로 반환하세요.
            4. 반드시 JSON 형식 {"destination": "장소명"} 또는 {"destination": null} 으로만 응답하세요.
            """);
        if (clovaHint != null && !clovaHint.isBlank()) {
            sb.append("\n참고용 1차 OCR 텍스트(오타나 불필요한 문구가 섞여 있을 수 있음): \"")
              .append(clovaHint.trim())
              .append("\"");
        }
        return sb.toString();
    }

    private String extractTextFromResponse(JsonNode root) {
        JsonNode parts = root.path("candidates").path(0).path("content").path("parts");
        if (!parts.isArray()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (JsonNode part : parts) {
            if (part.path("thought").asBoolean(false)) {
                continue;
            }
            String text = part.path("text").asText("");
            if (!text.isEmpty()) {
                sb.append(text);
            }
        }
        return sb.toString().trim();
    }

    private String parseDestinationJson(String raw) {
        String cleaned = raw.trim();
        if (cleaned.startsWith("```")) {
            int firstNewline = cleaned.indexOf('\n');
            int lastFence = cleaned.lastIndexOf("```");
            if (firstNewline >= 0 && lastFence > firstNewline) {
                cleaned = cleaned.substring(firstNewline + 1, lastFence).trim();
            }
        }
        try {
            JsonNode node = objectMapper.readTree(cleaned);
            JsonNode dest = node.path("destination");
            if (dest.isMissingNode() || dest.isNull()) {
                return null;
            }
            String val = dest.asText("").trim();
            if (val.isEmpty() || "null".equalsIgnoreCase(val)) {
                return null;
            }
            return val;
        } catch (Exception e) {
            log.warn("Gemini JSON 응답 파싱 실패: {}", raw);
            return null;
        }
    }

    private String resolveMimeType(MultipartFile file) {
        String contentType = file.getContentType();
        if (contentType != null && contentType.startsWith("image/")) {
            if ("image/jpg".equalsIgnoreCase(contentType)) {
                return "image/jpeg";
            }
            return contentType.toLowerCase();
        }
        String filename = file.getOriginalFilename();
        if (filename != null && filename.contains(".")) {
            String ext = filename.substring(filename.lastIndexOf('.') + 1).toLowerCase();
            return switch (ext) {
                case "png" -> "image/png";
                case "webp" -> "image/webp";
                case "heic", "heif" -> "image/heic";
                default -> "image/jpeg";
            };
        }
        return "image/jpeg";
    }
}
