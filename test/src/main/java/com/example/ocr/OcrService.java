package com.example.ocr;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OcrService {

    @Value("${naver.ocr.url}")
    private String apiUrl;

    @Value("${naver.ocr.secret}")
    private String secretKey;

    private final ObjectMapper objectMapper;
    private final RestClient restClient = RestClient.create();

    public String extractText(MultipartFile file) throws IOException {
        String base64Image = Base64.getEncoder().encodeToString(file.getBytes());
        String format = getFormat(file.getOriginalFilename());

        Map<String, Object> imageMap = Map.of(
                "format", format,
                "name", "destination",
                "data", base64Image
        );

        Map<String, Object> requestBody = Map.of(
                "version", "V2",
                "requestId", UUID.randomUUID().toString(),
                "timestamp", System.currentTimeMillis(),
                "images", List.of(imageMap)
        );

        String response = restClient.post()
                .uri(apiUrl)
                .header("X-OCR-SECRET", secretKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(requestBody)
                .retrieve()
                .body(String.class);

        return parseText(response);
    }

    private String parseText(String jsonResponse) {
        JsonNode root = objectMapper.readTree(jsonResponse);
        JsonNode fields = root.path("images").get(0).path("fields");

        StringBuilder sb = new StringBuilder();
        for (JsonNode field : fields) {
            sb.append(field.path("inferText").asText()).append(" ");
        }
        return sb.toString().trim();
    }

    private String getFormat(String filename) {
        if (filename == null || !filename.contains(".")) {
            return "jpg";
        }
        String ext = filename.substring(filename.lastIndexOf(".") + 1).toLowerCase();
        return ext.equals("jpeg") ? "jpg" : ext;
    }
}
