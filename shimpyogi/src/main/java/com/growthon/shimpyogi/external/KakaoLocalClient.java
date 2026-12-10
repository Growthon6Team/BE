package com.growthon.shimpyogi.external;

import com.fasterxml.jackson.databind.JsonNode;
import com.growthon.shimpyogi.api.dto.PlaceCandidateDto;
import com.growthon.shimpyogi.global.error.BusinessException;
import com.growthon.shimpyogi.global.error.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class KakaoLocalClient {

    private final RestClient defaultRestClient;

    @Value("${external.kakao.rest-api-key}")
    private String kakaoRestApiKey;

    public List<PlaceCandidateDto> searchPlaces(String query, Double lat, Double lng) {
        UriComponentsBuilder builder = UriComponentsBuilder
            .fromUriString("https://dapi.kakao.com/v2/local/search/keyword.json")
            .queryParam("query", query)
            .queryParam("size", 10);

        if (lat != null && lng != null) {
            builder.queryParam("y", lat)
                .queryParam("x", lng)
                .queryParam("sort", "distance");
        }

        URI uri = builder.build().encode(StandardCharsets.UTF_8).toUri();

        try {
            JsonNode root = defaultRestClient.get()
                .uri(uri)
                .header("Authorization", "KakaoAK " + kakaoRestApiKey)
                .retrieve()
                .body(JsonNode.class);

            List<PlaceCandidateDto> results = new ArrayList<>();
            if (root != null && root.has("documents")) {
                for (JsonNode doc : root.get("documents")) {
                    String placeId = doc.path("id").asText();
                    String placeName = doc.path("place_name").asText();
                    String roadAddr = doc.path("road_address_name").asText();
                    String addr = roadAddr.isBlank() ? doc.path("address_name").asText() : roadAddr;
                    double placeLng = Double.parseDouble(doc.path("x").asText("0"));
                    double placeLat = Double.parseDouble(doc.path("y").asText("0"));

                    results.add(new PlaceCandidateDto(placeId, placeName, addr, placeLat, placeLng));
                }
            }
            return results;
        } catch (Exception e) {
            log.error("카카오 장소 검색 API 호출 실패: {}", e.getMessage());
            throw new BusinessException(ErrorCode.EXTERNAL_API_ERROR);
        }
    }
}
