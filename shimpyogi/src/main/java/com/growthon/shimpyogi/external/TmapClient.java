package com.growthon.shimpyogi.external;

import com.fasterxml.jackson.databind.JsonNode;
import com.growthon.shimpyogi.global.config.TmapQuotaGuard;
import com.growthon.shimpyogi.global.error.BusinessException;
import com.growthon.shimpyogi.global.error.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class TmapClient {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter SEARCH_DTTM_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMddHHmm");

    private final RestClient defaultRestClient;
    private final TmapQuotaGuard quotaGuard;

    @Value("${external.tmap.app-key}")
    private String tmapAppKey;

    @Cacheable(
        value = "routeCache",
        key = "'WALK:' + T(Math).round(#p0 * 10000) + ':' + T(Math).round(#p1 * 10000) + ':' + T(Math).round(#p2 * 10000) + ':' + T(Math).round(#p3 * 10000) + ':' + #p4 + ':' + (#p5 == null ? '' : #p5)",
        unless = "#result == null"
    )
    public JsonNode requestPedestrianRoute(double startLat, double startLng,
                                           double destLat, double destLng,
                                           String searchOption, String passList) {
        quotaGuard.checkAndIncrement();

        Map<String, Object> body = new HashMap<>();
        body.put("startX", startLng);
        body.put("startY", startLat);
        body.put("endX", destLng);
        body.put("endY", destLat);
        body.put("startName", "%EC%B6%9C%EB%B0%9C%EC%A7%80");
        body.put("endName", "%EB%AA%A9%EC%A0%81%EC%A7%80");
        body.put("reqCoordType", "WGS84GEO");
        body.put("resCoordType", "WGS84GEO");
        body.put("searchOption", searchOption);
        if (passList != null && !passList.isBlank()) {
            body.put("passList", passList);
        }

        try {
            return defaultRestClient.post()
                .uri("https://apis.openapi.sk.com/tmap/routes/pedestrian?version=1")
                .header("appKey", tmapAppKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(JsonNode.class);
        } catch (Exception e) {
            log.warn("TMAP 보행자 API 호출 오류 (option={}): {}", searchOption, e.getMessage());
            return null;
        }
    }

    @Cacheable(
        value = "routeCache",
        key = "'TRANSIT:' + T(Math).round(#p0 * 10000) + ':' + T(Math).round(#p1 * 10000) + ':' + T(Math).round(#p2 * 10000) + ':' + T(Math).round(#p3 * 10000)",
        unless = "#result == null"
    )
    public JsonNode requestTransitRoute(double startLat, double startLng,
                                        double destLat, double destLng) {
        quotaGuard.checkAndIncrement();

        String searchDttm = ZonedDateTime.now(KST).format(SEARCH_DTTM_FORMATTER);

        Map<String, Object> body = new HashMap<>();
        body.put("startX", String.valueOf(startLng));
        body.put("startY", String.valueOf(startLat));
        body.put("endX", String.valueOf(destLng));
        body.put("endY", String.valueOf(destLat));
        body.put("count", 8);
        body.put("lang", 0);
        body.put("format", "json");
        body.put("searchDttm", searchDttm);

        try {
            return defaultRestClient.post()
                .uri("https://apis.openapi.sk.com/transit/routes")
                .header("appKey", tmapAppKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(JsonNode.class);
        } catch (Exception e) {
            log.error("TMAP 대중교통 API 호출 실패: {}", e.getMessage());
            throw new BusinessException(ErrorCode.EXTERNAL_API_ERROR);
        }
    }
}
