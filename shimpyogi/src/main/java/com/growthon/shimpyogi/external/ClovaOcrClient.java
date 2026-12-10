package com.growthon.shimpyogi.external;

import com.fasterxml.jackson.databind.JsonNode;
import com.growthon.shimpyogi.global.error.BusinessException;
import com.growthon.shimpyogi.global.error.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.multipart.MultipartFile;

import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class ClovaOcrClient {

    private final RestClient defaultRestClient;

    @Value("${external.clova.invoke-url}")
    private String invokeUrl;

    @Value("${external.clova.secret-key}")
    private String secretKey;

    public String extractText(MultipartFile file) {
        try {
            String base64Data = Base64.getEncoder().encodeToString(file.getBytes());
            String ext = resolveExtension(file.getOriginalFilename());

            Map<String, Object> imageObj = Map.of(
                "format", ext,
                "name", "destination_note",
                "data", base64Data
            );

            Map<String, Object> body = Map.of(
                "version", "V2",
                "requestId", UUID.randomUUID().toString(),
                "timestamp", System.currentTimeMillis(),
                "lang", "ko",
                "images", List.of(imageObj)
            );

            JsonNode root = defaultRestClient.post()
                .uri(invokeUrl)
                .header("X-OCR-SECRET", secretKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(JsonNode.class);

            if (root == null || !root.has("images") || root.get("images").isEmpty()) {
                return "";
            }

            JsonNode fields = root.get("images").get(0).path("fields");
            StringBuilder sb = new StringBuilder();
            for (JsonNode field : fields) {
                String text = field.path("inferText").asText("").trim();
                if (!text.isEmpty()) {
                    if (!sb.isEmpty()) sb.append(" ");
                    sb.append(text);
                }
            }
            return sb.toString().trim();
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("Naver CLOVA OCR 호출 실패: {}", e.getMessage());
            throw new BusinessException(ErrorCode.EXTERNAL_API_ERROR);
        }
    }

    private String resolveExtension(String filename) {
        if (filename == null || !filename.contains(".")) return "jpg";
        String ext = filename.substring(filename.lastIndexOf('.') + 1).toLowerCase();
        return List.of("jpg", "jpeg", "png", "pdf", "tiff").contains(ext) ? ext : "jpg";
    }
}
