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
        List<LatLngDto> path,
        List<GuideDto> guides,
        List<ShelterDto> shelters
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
