package com.growthon.shimpyogi.external;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class SeoulSubwayClient {

    private final RestClient defaultRestClient;

    @Value("${external.seoul-subway.api-key:}")
    private String apiKey;

    public record RawSubwayArrival(
        String subwayId,
        String updnLine,
        String trainLineNm,
        String statnNm,
        Integer barvlDt,
        String arvlMsg2,
        String arvlMsg3,
        String btrainSttus,
        boolean lastTrain,
        String ordkey
    ) {}

    @Cacheable(
        value = "subwayArrivalCache",
        key = "#p0",
        unless = "#result == null || #result.isEmpty()"
    )
    public List<RawSubwayArrival> getRealtimeArrivals(String normalizedStationName) {
        if (apiKey == null || apiKey.isBlank() || normalizedStationName == null || normalizedStationName.isBlank()) {
            return List.of();
        }

        try {
            JsonNode root = defaultRestClient.get()
                .uri("http://swopenAPI.seoul.go.kr/api/subway/{key}/json/realtimeStationArrival/0/20/{station}",
                    apiKey.trim(), normalizedStationName)
                .retrieve()
                .body(JsonNode.class);

            if (root == null) {
                return List.of();
            }

            JsonNode list = root.path("realtimeArrivalList");
            if (!list.isArray() || list.isEmpty()) {
                return List.of();
            }

            List<RawSubwayArrival> result = new ArrayList<>();
            for (JsonNode item : list) {
                Integer barvlDt = parseIntOrNull(item.path("barvlDt").asText(""));
                boolean lastTrain = "1".equals(item.path("lstcarAt").asText("0").trim());

                result.add(new RawSubwayArrival(
                    item.path("subwayId").asText("").trim(),
                    item.path("updnLine").asText("").trim(),
                    item.path("trainLineNm").asText("").trim(),
                    item.path("statnNm").asText("").trim(),
                    barvlDt,
                    item.path("arvlMsg2").asText(null),
                    item.path("arvlMsg3").asText(null),
                    item.path("btrainSttus").asText("일반").trim(),
                    lastTrain,
                    item.path("ordkey").asText("")
                ));
            }
            return result;
        } catch (Exception e) {
            log.warn("서울시 지하철 실시간 도착 API 호출 오류 (station={}): {}", normalizedStationName, e.getMessage());
            return List.of();
        }
    }

    private Integer parseIntOrNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
