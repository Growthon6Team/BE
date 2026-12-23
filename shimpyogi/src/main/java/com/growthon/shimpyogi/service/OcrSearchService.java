package com.growthon.shimpyogi.service;

import com.growthon.shimpyogi.api.dto.OcrSearchResponse;
import com.growthon.shimpyogi.api.dto.PlaceCandidateDto;
import com.growthon.shimpyogi.domain.history.OcrHistory;
import com.growthon.shimpyogi.domain.history.OcrHistoryRepository;
import com.growthon.shimpyogi.external.ClovaOcrClient;
import com.growthon.shimpyogi.external.GeminiOcrClient;
import com.growthon.shimpyogi.external.KakaoLocalClient;
import com.growthon.shimpyogi.global.error.BusinessException;
import com.growthon.shimpyogi.global.error.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class OcrSearchService {

    private final ClovaOcrClient clovaOcrClient;
    private final GeminiOcrClient geminiOcrClient;
    private final KakaoLocalClient kakaoLocalClient;
    private final OcrHistoryRepository ocrHistoryRepository;

    public OcrSearchResponse recognizeAndSearch(MultipartFile file, Double lat, Double lng) {
        String rawText = "";
        boolean clovaFailed = false;
        BusinessException clovaException = null;

        try {
            rawText = clovaOcrClient.extractText(file);
        } catch (BusinessException e) {
            clovaFailed = true;
            clovaException = e;
            log.warn("CLOVA OCR 실패, Gemini Vision Fallback 시도: {}", e.getMessage());
        }

        String cleaned = cleanOcrText(rawText);

        if (cleaned.isEmpty()) {
            String aiText = tryGeminiFallback(file, null, clovaFailed, clovaException);
            cleaned = cleanOcrText(aiText);

            if (cleaned.isEmpty()) {
                ocrHistoryRepository.save(OcrHistory.builder()
                    .rawText(null)
                    .status("FAILED")
                    .build());
                throw new BusinessException(ErrorCode.OCR_TEXT_NOT_FOUND);
            }

            List<PlaceCandidateDto> aiCandidates = kakaoLocalClient.searchPlaces(cleaned, lat, lng);
            saveSuccessHistory(cleaned);
            log.info("OCR Gemini 1차 Fallback 성공: '{}'", cleaned);
            return new OcrSearchResponse(cleaned, aiCandidates);
        }

        List<PlaceCandidateDto> candidates = kakaoLocalClient.searchPlaces(cleaned, lat, lng);
        if (!candidates.isEmpty()) {
            saveSuccessHistory(cleaned);
            return new OcrSearchResponse(cleaned, candidates);
        }

        log.info("카카오 검색 결과 0건 (query='{}'), Gemini 보정 시도", cleaned);
        String aiText = tryGeminiFallback(file, rawText, false, null);
        String aiCleaned = cleanOcrText(aiText);

        if (!aiCleaned.isEmpty() && !aiCleaned.equals(cleaned)) {
            List<PlaceCandidateDto> aiCandidates = kakaoLocalClient.searchPlaces(aiCleaned, lat, lng);
            saveSuccessHistory(aiCleaned);
            log.info("OCR Gemini 2차 보정 적용: '{}' -> '{}' (결과 {}건)", cleaned, aiCleaned, aiCandidates.size());
            return new OcrSearchResponse(aiCleaned, aiCandidates);
        }

        saveSuccessHistory(cleaned);
        return new OcrSearchResponse(cleaned, candidates);
    }

    private String tryGeminiFallback(MultipartFile file, String clovaHint,
                                     boolean clovaFailed, BusinessException clovaException) {
        if (!geminiOcrClient.isConfigured()) {
            if (clovaFailed && clovaException != null) {
                throw clovaException;
            }
            return "";
        }

        try {
            return geminiOcrClient.extractDestination(file, clovaHint).orElse("");
        } catch (BusinessException e) {
            if (clovaFailed) {
                throw e;
            }
            log.warn("Gemini Fallback 실패 — 기존 흐름으로 복귀: {}", e.getMessage());
            return "";
        }
    }

    private void saveSuccessHistory(String text) {
        ocrHistoryRepository.save(OcrHistory.builder()
            .rawText(text)
            .status("SUCCESS")
            .build());
    }

    private String cleanOcrText(String text) {
        if (text == null) return "";
        return text.replaceAll("[^가-힣a-zA-Z0-9\\s-]", " ")
                   .replaceAll("\\s+", " ")
                   .trim();
    }
}
