package com.growthon.shimpyogi.service;

import java.util.Map;
import java.util.regex.Pattern;

public final class TransitColorMapper {

    public static final String DEFAULT_COLOR = "#808080";
    public static final String DEFAULT_TEXT_COLOR = "#FFFFFF";
    public static final String NIGHT_BUS_COLOR = "#3D5BAB";
    public static final String NIGHT_BUS_TEXT_COLOR = "#FFC600";

    private static final Pattern NIGHT_BUS_NUMBER_PATTERN = Pattern.compile("^N\\d+.*");

    public record ColorPair(String color, String textColor) {}

    // 서울 버스 유형 코드(TMAP BUS type) -> HEX
    private static final Map<Integer, String> BUS_TYPE_COLORS = Map.ofEntries(
        Map.entry(1, "#33CC99"),  // 일반 (경기도)
        Map.entry(3, "#53B332"),  // 마을
        Map.entry(11, "#0068B7"), // 간선
        Map.entry(12, "#53B332"), // 지선
        Map.entry(13, "#F2B70A"), // 순환
        Map.entry(14, "#E60012")  // 광역
    );

    // 지하철·도시철도·광역철도 노선 코드(TMAP SUBWAY type) -> HEX
    private static final Map<Integer, String> SUBWAY_TYPE_COLORS = Map.ofEntries(
        // 서울 도시철도 (본선 + 지선/급행/특급 코드 포함)
        Map.entry(1, "#004A85"),   // 1호선
        Map.entry(117, "#004A85"), // 1호선(급행)
        Map.entry(118, "#004A85"), // 1호선(특급)
        Map.entry(2, "#00A23F"),   // 2호선
        Map.entry(10, "#00A23F"),  // 2호선(성수지선)
        Map.entry(11, "#00A23F"),  // 2호선(신정지선)
        Map.entry(3, "#ED6C00"),   // 3호선
        Map.entry(4, "#009BCE"),   // 4호선
        Map.entry(119, "#009BCE"), // 4호선(급행)
        Map.entry(5, "#794698"),   // 5호선
        Map.entry(6, "#7C4932"),   // 6호선
        Map.entry(7, "#6E7E31"),   // 7호선
        Map.entry(8, "#D11D70"),   // 8호선
        Map.entry(9, "#A49D87"),   // 9호선
        Map.entry(120, "#A49D87"), // 9호선(급행)

        // 수도권 도시철도(중전철)
        Map.entry(104, "#6AC2B3"), // 경의중앙선
        Map.entry(122, "#6AC2B3"), // 경의중앙선(급행)
        Map.entry(100, "#ECA300"), // 수인분당선
        Map.entry(121, "#ECA300"), // 수인분당선(급행)
        Map.entry(109, "#B81B30"), // 신분당선
        Map.entry(21, "#B4C7E7"),  // 인천1호선
        Map.entry(101, "#0079AC"), // 공항철도
        Map.entry(124, "#0079AC"), // 공항철도(급행)

        // 수도권 도시철도(경전철)
        Map.entry(113, "#BACC50"), // 우이신설선
        Map.entry(116, "#5E7DBB"), // 신림선
        Map.entry(110, "#F0831E"), // 의정부경전철
        Map.entry(107, "#44A436"), // 용인에버라인
        Map.entry(22, "#F4A462"),  // 인천2호선
        Map.entry(115, "#957326"), // 김포골드라인

        // 광역철도
        Map.entry(108, "#007A62"), // 경춘선
        Map.entry(123, "#007A62"), // 경춘선(급행)
        Map.entry(112, "#0B318F"), // 경강선
        Map.entry(114, "#5EAC41")  // 서해선
    );

    private TransitColorMapper() {}

    public static ColorPair resolve(String legType, Integer routeType, String routeName) {
        if ("WALK".equals(legType)) {
            return new ColorPair(null, null);
        }

        if ("BUS".equals(legType)) {
            if (isNightBus(routeName)) {
                return new ColorPair(NIGHT_BUS_COLOR, NIGHT_BUS_TEXT_COLOR);
            }
            String color = (routeType != null)
                ? BUS_TYPE_COLORS.getOrDefault(routeType, DEFAULT_COLOR)
                : DEFAULT_COLOR;
            return new ColorPair(color, DEFAULT_TEXT_COLOR);
        }

        if ("SUBWAY".equals(legType)) {
            String color = (routeType != null)
                ? SUBWAY_TYPE_COLORS.getOrDefault(routeType, DEFAULT_COLOR)
                : DEFAULT_COLOR;
            return new ColorPair(color, DEFAULT_TEXT_COLOR);
        }

        return new ColorPair(DEFAULT_COLOR, DEFAULT_TEXT_COLOR);
    }

    private static boolean isNightBus(String routeName) {
        if (routeName == null || routeName.isBlank()) {
            return false;
        }
        String trimmed = routeName.trim();
        if (trimmed.contains("심야")) {
            return true;
        }
        int colonIdx = trimmed.indexOf(':');
        String numberPart = (colonIdx >= 0) ? trimmed.substring(colonIdx + 1).trim() : trimmed;
        return NIGHT_BUS_NUMBER_PATTERN.matcher(numberPart.toUpperCase()).matches();
    }
}
