package com.growthon.shimpyogi.service;

import com.growthon.shimpyogi.api.dto.SubwayArrivalResponse;
import com.growthon.shimpyogi.api.dto.SubwayArrivalResponse.SubwayDirectionArrivalDto;
import com.growthon.shimpyogi.external.SeoulSubwayClient;
import com.growthon.shimpyogi.external.SeoulSubwayClient.RawSubwayArrival;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.DayOfWeek;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class SubwayArrivalService {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private static final Map<String, String> SUBWAY_ID_TO_NAME = Map.ofEntries(
        Map.entry("1001", "1호선"),
        Map.entry("1002", "2호선"),
        Map.entry("1003", "3호선"),
        Map.entry("1004", "4호선"),
        Map.entry("1005", "5호선"),
        Map.entry("1006", "6호선"),
        Map.entry("1007", "7호선"),
        Map.entry("1008", "8호선"),
        Map.entry("1009", "9호선"),
        Map.entry("1063", "경의중앙선"),
        Map.entry("1065", "공항철도"),
        Map.entry("1067", "경춘선"),
        Map.entry("1075", "수인분당선"),
        Map.entry("1077", "신분당선"),
        Map.entry("1092", "우이신설선"),
        Map.entry("1093", "서해선"),
        Map.entry("1081", "경강선"),
        Map.entry("1032", "GTX-A")
    );

    private static final Map<Integer, String> TMAP_TYPE_TO_SUBWAY_ID = Map.ofEntries(
        Map.entry(1, "1001"), Map.entry(117, "1001"), Map.entry(118, "1001"),
        Map.entry(2, "1002"), Map.entry(10, "1002"), Map.entry(11, "1002"),
        Map.entry(3, "1003"),
        Map.entry(4, "1004"), Map.entry(119, "1004"),
        Map.entry(5, "1005"),
        Map.entry(6, "1006"),
        Map.entry(7, "1007"),
        Map.entry(8, "1008"),
        Map.entry(9, "1009"), Map.entry(120, "1009"),
        Map.entry(104, "1063"), Map.entry(122, "1063"),
        Map.entry(101, "1065"), Map.entry(124, "1065"),
        Map.entry(108, "1067"), Map.entry(123, "1067"),
        Map.entry(100, "1075"), Map.entry(121, "1075"),
        Map.entry(109, "1077"),
        Map.entry(113, "1092"),
        Map.entry(114, "1093"),
        Map.entry(112, "1081")
    );

    private final SeoulSubwayClient seoulSubwayClient;

    public SubwayArrivalResponse getArrivals(String stationName, String lineName, Integer routeType) {
        String normalizedStation = normalizeStationName(stationName);
        String targetSubwayId = resolveSubwayId(routeType, lineName);

        List<RawSubwayArrival> rawList = seoulSubwayClient.getRealtimeArrivals(normalizedStation);

        List<RawSubwayArrival> filtered = rawList;
        if (targetSubwayId != null) {
            filtered = rawList.stream()
                .filter(r -> targetSubwayId.equals(r.subwayId()))
                .toList();
        }

        if (filtered.isEmpty()) {
            String resolvedName = (targetSubwayId != null)
                ? SUBWAY_ID_TO_NAME.getOrDefault(targetSubwayId, lineName)
                : lineName;
            int estimated = estimateAverageIntervalMinutes(targetSubwayId);
            SubwayDirectionArrivalDto fallback = new SubwayDirectionArrivalDto(
                targetSubwayId, resolvedName, null, null,
                false, estimated, "ESTIMATED",
                null, null, null, null, false,
                null, null
            );
            return new SubwayArrivalResponse(normalizedStation, resolvedName, List.of(fallback));
        }

        // 호선 + 상/하행(내/외선) 단위로 묶어 1·2번째 열차 추출
        Map<String, List<RawSubwayArrival>> grouped = new LinkedHashMap<>();
        for (RawSubwayArrival r : filtered) {
            String key = r.subwayId() + ":" + r.updnLine();
            grouped.computeIfAbsent(key, k -> new ArrayList<>()).add(r);
        }

        List<SubwayDirectionArrivalDto> arrivals = new ArrayList<>();
        for (List<RawSubwayArrival> group : grouped.values()) {
            group.sort(Comparator.comparing(RawSubwayArrival::ordkey));
            RawSubwayArrival first = group.get(0);
            RawSubwayArrival second = group.size() > 1 ? group.get(1) : null;

            String resolvedLineName = SUBWAY_ID_TO_NAME.getOrDefault(first.subwayId(), lineName);
            Integer intervalMinutes = null;
            String intervalSource = "ESTIMATED";

            if (second != null && first.barvlDt() != null && second.barvlDt() != null
                && second.barvlDt() > first.barvlDt()) {
                int diffSec = second.barvlDt() - first.barvlDt();
                intervalMinutes = Math.max(1, (int) Math.round(diffSec / 60.0));
                intervalSource = "REALTIME";
            } else {
                intervalMinutes = estimateAverageIntervalMinutes(first.subwayId());
            }

            arrivals.add(new SubwayDirectionArrivalDto(
                first.subwayId(),
                resolvedLineName,
                first.updnLine(),
                first.trainLineNm(),
                true,
                intervalMinutes,
                intervalSource,
                first.arvlMsg2(),
                first.barvlDt(),
                first.arvlMsg3(),
                first.btrainSttus(),
                first.lastTrain(),
                second != null ? second.arvlMsg2() : null,
                second != null ? second.barvlDt() : null
            ));
        }

        String displayLineName = (targetSubwayId != null)
            ? SUBWAY_ID_TO_NAME.getOrDefault(targetSubwayId, lineName)
            : lineName;
        return new SubwayArrivalResponse(normalizedStation, displayLineName, arrivals);
    }

    private String normalizeStationName(String stationName) {
        if (stationName == null) return "";
        String cleaned = stationName.replaceAll("\\([^)]*\\)", "").trim();
        if (cleaned.length() > 1 && cleaned.endsWith("역")) {
            cleaned = cleaned.substring(0, cleaned.length() - 1);
        }
        return cleaned;
    }

    private String resolveSubwayId(Integer routeType, String lineName) {
        if (routeType != null && TMAP_TYPE_TO_SUBWAY_ID.containsKey(routeType)) {
            return TMAP_TYPE_TO_SUBWAY_ID.get(routeType);
        }
        if (lineName == null || lineName.isBlank()) {
            return null;
        }
        String norm = lineName.replaceAll("\\s+", "");
        for (Map.Entry<String, String> entry : SUBWAY_ID_TO_NAME.entrySet()) {
            if (norm.contains(entry.getValue())) {
                return entry.getKey();
            }
        }
        return null;
    }

    private int estimateAverageIntervalMinutes(String subwayId) {
        ZonedDateTime now = ZonedDateTime.now(KST);
        boolean isWeekday = now.getDayOfWeek() != DayOfWeek.SATURDAY && now.getDayOfWeek() != DayOfWeek.SUNDAY;
        int hour = now.getHour();
        boolean isRushHour = isWeekday && ((hour >= 7 && hour <= 9) || (hour >= 18 && hour <= 20));

        if (subwayId == null) {
            return isRushHour ? 5 : 8;
        }
        return switch (subwayId) {
            case "1002" -> isRushHour ? 3 : 5;                                 // 2호선
            case "1001", "1003", "1004", "1005", "1007", "1009" -> isRushHour ? 4 : 6;
            case "1006", "1008", "1075", "1077", "1092" -> isRushHour ? 5 : 8; // 6·8·수인분당·신분당·우이신설
            case "1063", "1065", "1093" -> isRushHour ? 8 : 12;                // 경의중앙·공항철도·서해선
            case "1067", "1081" -> isRushHour ? 12 : 20;                       // 경춘·경강선
            default -> isRushHour ? 5 : 8;
        };
    }
}
