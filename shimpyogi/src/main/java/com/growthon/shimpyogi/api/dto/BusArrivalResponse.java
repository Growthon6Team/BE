package com.growthon.shimpyogi.api.dto;

import java.util.List;

public record BusArrivalResponse(
    String arsId,
    String stationName,
    List<BusArrivalItemDto> buses
) {
    public record BusArrivalItemDto(
        String requestedName,
        String busNumber,
        boolean found,
        Integer intervalMinutes,
        String arrivalMsg1,
        String arrivalMsg2,
        boolean lowFloor1,
        boolean lowFloor2,
        String direction
    ) {}
}
