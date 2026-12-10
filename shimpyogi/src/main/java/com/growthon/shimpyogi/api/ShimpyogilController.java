package com.growthon.shimpyogi.api;

import com.growthon.shimpyogi.api.dto.OcrSearchResponse;
import com.growthon.shimpyogi.api.dto.PlaceSearchResponse;
import com.growthon.shimpyogi.api.dto.RouteSearchRequest;
import com.growthon.shimpyogi.api.dto.RouteSearchResponse;
import com.growthon.shimpyogi.global.error.BusinessException;
import com.growthon.shimpyogi.global.error.ErrorCode;
import com.growthon.shimpyogi.service.OcrSearchService;
import com.growthon.shimpyogi.service.PlaceSearchService;
import com.growthon.shimpyogi.service.RouteSearchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@Tag(name = "쉼표길 API", description = "OCR 목적지 인식, 장소 검색, 맞춤 경로 탐색 API")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class ShimpyogilController {

    private final OcrSearchService ocrSearchService;
    private final PlaceSearchService placeSearchService;
    private final RouteSearchService routeSearchService;

    @Operation(summary = "1. 종이 목적지 사진 OCR 인식 및 장소 검색")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "인식 및 후보 검색 성공"),
        @ApiResponse(responseCode = "400", description = "INVALID_IMAGE_FILE: 이미지 누락 또는 10MB 초과"),
        @ApiResponse(responseCode = "422", description = "OCR_TEXT_NOT_FOUND: 사진에서 글자를 읽지 못함"),
        @ApiResponse(responseCode = "502", description = "EXTERNAL_API_ERROR: CLOVA OCR 또는 카카오 API 오류")
    })
    @PostMapping(value = "/ocr/search", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<OcrSearchResponse> searchByOcr(
        @RequestPart(value = "file", required = false) MultipartFile file,
        @RequestPart(value = "image", required = false) MultipartFile image,
        @RequestParam(required = false) Double lat,
        @RequestParam(required = false) Double lng
    ) {
        MultipartFile targetFile = (file != null && !file.isEmpty()) ? file : image;
        if (targetFile == null || targetFile.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_IMAGE_FILE);
        }
        return ResponseEntity.ok(ocrSearchService.recognizeAndSearch(targetFile, lat, lng));
    }

    @Operation(summary = "2. 출발지·목적지 텍스트 장소 검색")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "검색 성공 (결과 0건이면 빈 배열 반환)"),
        @ApiResponse(responseCode = "400", description = "INVALID_REQUEST: 검색어 공백 또는 100자 초과"),
        @ApiResponse(responseCode = "502", description = "EXTERNAL_API_ERROR: 카카오 장소 검색 API 오류")
    })
    @GetMapping("/places/search")
    public ResponseEntity<PlaceSearchResponse> searchPlaces(
        @RequestParam String query,
        @RequestParam(required = false) Double lat,
        @RequestParam(required = false) Double lng
    ) {
        String trimmed = (query == null) ? "" : query.trim();
        if (trimmed.isEmpty() || trimmed.length() > 100) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "장소 이름이나 주소를 1~100자로 입력해 주세요.");
        }
        return ResponseEntity.ok(placeSearchService.search(trimmed, lat, lng));
    }

    @Operation(summary = "3. 도보·대중교통 맞춤 경로 탐색 (최대 3개 + 주변 쉼터)")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "경로 탐색 성공"),
        @ApiResponse(responseCode = "400", description = "INVALID_REQUEST: 좌표 누락 또는 잘못된 mode"),
        @ApiResponse(responseCode = "404", description = "ROUTE_NOT_FOUND: 탐색된 경로가 없음"),
        @ApiResponse(responseCode = "502", description = "EXTERNAL_API_ERROR: TMAP API 오류 또는 일일 한도 초과")
    })
    @PostMapping("/routes/search")
    public ResponseEntity<RouteSearchResponse> searchRoutes(@Valid @RequestBody RouteSearchRequest request) {
        return ResponseEntity.ok(routeSearchService.searchRoutes(request));
    }
}
