package com.growthon.shimpyogi.external;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.growthon.shimpyogi.global.error.BusinessException;
import com.growthon.shimpyogi.global.error.ErrorCode;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;

@Component
public class SeoulBusClient {

    private static final String BASE_URL = "http://ws.bus.go.kr/api/rest/stationinfo";

    private final RestClient publicDataRestClient;
    private final ObjectMapper objectMapper;
    private final String serviceKey;

    public SeoulBusClient(
        @Qualifier("publicDataRestClient") RestClient publicDataRestClient,
        ObjectMapper objectMapper,
        @Value("${external.public-data.service-key:}") String serviceKey
    ) {
        this.publicDataRestClient = publicDataRestClient;
        this.objectMapper = objectMapper;
        this.serviceKey = serviceKey;
    }

    public record NearbyStation(String arsId, String stationName, double lat, double lng, double distance) {}

    public record RawBusArrival(
        String rtNm,
        Integer term,
        String arrmsg1,
        String arrmsg2,
        boolean lowFloor1,
        boolean lowFloor2,
        String direction
    ) {}

    @Cacheable(
        value = "busStationCache",
        key = "T(Math).round(#p0 * 10000) + ':' + T(Math).round(#p1 * 10000)"
    )
    public List<NearbyStation> findNearbyStations(double lat, double lng) {
        ensureKeyConfigured();
        String url = BASE_URL + "/getStationByPos"
            + "?serviceKey=" + serviceKey.trim()
            + "&tmX=" + lng
            + "&tmY=" + lat
            + "&radius=250"
            + "&resultType=json";

        List<JsonNode> items = fetchItemList(url);
        List<NearbyStation> result = new ArrayList<>();
        for (JsonNode item : items) {
            String arsId = item.path("arsId").asText("").trim();
            if (arsId.isEmpty() || "0".equals(arsId)) continue;
            result.add(new NearbyStation(
                arsId,
                item.path("stationNm").asText(""),
                item.path("gpsY").asDouble(0),
                item.path("gpsX").asDouble(0),
                item.path("dist").asDouble(9999)
            ));
        }
        return result;
    }

    @Cacheable(value = "busArrivalCache", key = "#p0")
    public List<RawBusArrival> getStationArrivalsByArsId(String arsId) {
        ensureKeyConfigured();
        String url = BASE_URL + "/getStationByUid"
            + "?serviceKey=" + serviceKey.trim()
            + "&arsId=" + arsId.trim()
            + "&resultType=json";

        List<JsonNode> items = fetchItemList(url);
        List<RawBusArrival> result = new ArrayList<>();
        for (JsonNode item : items) {
            result.add(new RawBusArrival(
                item.path("rtNm").asText("").trim(),
                parseNullableInt(item.path("term").asText("")),
                blankToNull(item.path("arrmsg1").asText("")),
                blankToNull(item.path("arrmsg2").asText("")),
                "1".equals(item.path("busType1").asText("").trim()),
                "1".equals(item.path("busType2").asText("").trim()),
                blankToNull(item.path("adirection").asText(""))
            ));
        }
        return result;
    }

    private List<JsonNode> fetchItemList(String url) {
        try {
            String body = publicDataRestClient.get()
                .uri(URI.create(url))
                .retrieve()
                .body(String.class);

            if (body == null || body.isBlank() || !body.trim().startsWith("{")) {
                throw new BusinessException(ErrorCode.EXTERNAL_API_ERROR, "서울시 버스 API 응답 형식이 올바르지 않습니다.");
            }

            JsonNode root = objectMapper.readTree(body);
            String headerCd = root.path("msgHeader").path("headerCd").asText("");
            if ("4".equals(headerCd)) {
                return List.of();
            }
            if (!"0".equals(headerCd)) {
                String headerMsg = root.path("msgHeader").path("headerMsg").asText("알 수 없는 오류");
                throw new BusinessException(ErrorCode.EXTERNAL_API_ERROR, "서울시 버스 API 오류: " + headerMsg);
            }

            JsonNode itemList = root.path("msgBody").path("itemList");
            List<JsonNode> items = new ArrayList<>();
            if (itemList.isArray()) {
                itemList.forEach(items::add);
            } else if (itemList.isObject()) {
                items.add(itemList);
            }
            return items;
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.EXTERNAL_API_ERROR, "서울시 버스 실시간 정보 조회에 실패했습니다.");
        }
    }

    private void ensureKeyConfigured() {
        if (serviceKey == null || serviceKey.isBlank()) {
            throw new BusinessException(ErrorCode.EXTERNAL_API_ERROR, "공공데이터 API 키(PUBLIC_DATA_SERVICE_KEY)가 설정되지 않았습니다.");
        }
    }

    private Integer parseNullableInt(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String blankToNull(String raw) {
        return (raw == null || raw.isBlank()) ? null : raw.trim();
    }
}
