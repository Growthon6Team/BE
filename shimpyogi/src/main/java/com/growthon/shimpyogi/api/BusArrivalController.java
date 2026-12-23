package com.growthon.shimpyogi.api;

import com.growthon.shimpyogi.api.dto.BusArrivalResponse;
import com.growthon.shimpyogi.service.BusArrivalService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "쉼표길 API")
@RestController
@RequestMapping("/api/v1/buses")
@RequiredArgsConstructor
public class BusArrivalController {

    private final BusArrivalService busArrivalService;

    @Operation(summary = "4. 승차 정류장 버스 실시간 도착·배차간격·저상버스 조회 (서울)")
    @GetMapping("/arrivals")
    public ResponseEntity<BusArrivalResponse> getBusArrivals(
        @Parameter(description = "승차 정류장명 (예: 고속터미널(중))")
        @RequestParam(name = "stopName", required = false) String stopName,
        @Parameter(description = "승차 정류장 위도", required = true)
        @RequestParam("lat") double lat,
        @Parameter(description = "승차 정류장 경도", required = true)
        @RequestParam("lng") double lng,
        @Parameter(description = "조회할 버스 목록 (예: 광역:M6427,간선:143 — 비우면 정류장 전체 버스 반환)")
        @RequestParam(name = "busNames", required = false) List<String> busNames
    ) {
        return ResponseEntity.ok(busArrivalService.getArrivals(stopName, lat, lng, busNames));
    }
}
