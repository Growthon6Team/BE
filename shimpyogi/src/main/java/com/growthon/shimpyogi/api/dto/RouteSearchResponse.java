package com.growthon.shimpyogi.api.dto;

import java.util.List;

public record RouteSearchResponse(
    String mode,
    List<RouteOptionDto> routes
) {
    public record RouteOptionDto(
        String criterion,
        String title,
        String summaryText,
        int totalTime,
        int totalDistance,
        int walkTime,
        int transferCount,
        int shelterCount,
        List<LegDto> legs
    ) {}

    public record LegDto(
        String legType,
        int distance,
        int time,
        String routeName,
        Integer routeType,
        String color,
        String textColor,
        List<String> otherBusNames,
        String direction,
        String startStopName,
        String platform,
        String endStopName,
        Integer stationCount,
        List<StopDto> stops,       // 신규 추가: 경유 정류장/역 목록 (도보/없으면 [])
        List<LatLngDto> path,
        List<GuideDto> guides,
        List<ShelterDto> shelters
    ) {}

    public record StopDto(
        int index,      // 순서 (0부터 시작)
        String id,      // 정류장/역 ID (stationID)
        String name,    // 정류장/역 이름 (stationName)
        double lat,     // 위도 (숫자)
        double lng      // 경도 (숫자)
    ) {}

    public record LatLngDto(double lat, double lng) {}

    public record GuideDto(int turnType, int distance, String description) {}

    public record ShelterDto(
        Long id,
        String shelterType,
        String name,
        double lat,
        double lng,
        String openHours
    ) {}
}
