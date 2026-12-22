package com.growthon.shimpyogi.api;

import com.growthon.shimpyogi.api.dto.SubwayArrivalResponse;
import com.growthon.shimpyogi.service.SubwayArrivalService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "쉼표길 API")
@RestController
@RequestMapping("/api/v1/subways")
@RequiredArgsConstructor
public class SubwayArrivalController {

    private final SubwayArrivalService subwayArrivalService;

    @Operation(summary = "5. 승차 지하철역 실시간 도착·배차간격 조회 (수도권)")
    @GetMapping("/arrivals")
    public ResponseEntity<SubwayArrivalResponse> getSubwayArrivals(
        @Parameter(description = "승차 역명 (예: 강남, 서울역, 교대)", required = true)
        @RequestParam(name = "stationName") String stationName,
        @Parameter(description = "노선명 (선택, 예: 수도권2호선, 4호선 — 비우면 해당 역 전체 호선 반환)")
        @RequestParam(name = "lineName", required = false) String lineName,
        @Parameter(description = "TMAP 지하철 노선 유형 코드 (선택, 예: 2, 4, 109)")
        @RequestParam(name = "routeType", required = false) Integer routeType
    ) {
        return ResponseEntity.ok(subwayArrivalService.getArrivals(stationName, lineName, routeType));
    }
}
