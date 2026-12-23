package com.growthon.shimpyogi.api.dto;

import java.util.List;

public record SubwayArrivalResponse(
    String stationName,
    String lineName,
    List<SubwayDirectionArrivalDto> arrivals
) {
    public record SubwayDirectionArrivalDto(
        String subwayId,          // 서울시 호선 ID (예: "1002")
        String lineName,          // 호선명 (예: "2호선")
        String updnLine,          // 상행/하행/내선/외선
        String direction,         // 행선지·방면 (예: "성수행 - 역삼방면")
        boolean found,            // 실시간 API 매칭 여부
        Integer intervalMinutes,  // 배차간격 (분) — 실시간 1·2열차 차이 또는 평균 배차간격
        String intervalSource,    // "REALTIME" 또는 "ESTIMATED"
        String arrivalMsg1,       // 첫 번째 열차 도착 메시지 (예: "3분 후", "전역 도착")
        Integer arrivalSec1,      // 첫 번째 열차 도착 예정 초
        String currentStation1,   // 첫 번째 열차 현재 위치 역명
        String trainType1,        // 일반 / 급행 / ITX
        boolean lastTrain1,       // 첫 번째 열차 막차 여부
        String arrivalMsg2,       // 두 번째 열차 도착 메시지
        Integer arrivalSec2       // 두 번째 열차 도착 예정 초
    ) {}
}
