package com.growthon.shimpyogi.service;

import com.growthon.shimpyogi.api.dto.OcrSearchResponse;
import com.growthon.shimpyogi.api.dto.PlaceCandidateDto;
import com.growthon.shimpyogi.domain.history.OcrHistory;
import com.growthon.shimpyogi.domain.history.OcrHistoryRepository;
import com.growthon.shimpyogi.external.ClovaOcrClient;
import com.growthon.shimpyogi.external.KakaoLocalClient;
import com.growthon.shimpyogi.global.error.BusinessException;
import com.growthon.shimpyogi.global.error.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Service
@RequiredArgsConstructor
public class OcrSearchService {

    private final ClovaOcrClient clovaOcrClient;
    private final KakaoLocalClient kakaoLocalClient;
    private final OcrHistoryRepository ocrHistoryRepository;

    public OcrSearchResponse recognizeAndSearch(MultipartFile file, Double lat, Double lng) {
        String rawText = clovaOcrClient.extractText(file);
        String cleaned = cleanOcrText(rawText);

        if (cleaned.isEmpty()) {
            ocrHistoryRepository.save(OcrHistory.builder()
                .rawText(null)
                .status("FAILED")
                .build());
            throw new BusinessException(ErrorCode.OCR_TEXT_NOT_FOUND);
        }

        List<PlaceCandidateDto> candidates = kakaoLocalClient.searchPlaces(cleaned, lat, lng);

        ocrHistoryRepository.save(OcrHistory.builder()
            .rawText(cleaned)
            .status("SUCCESS")
            .build());

        return new OcrSearchResponse(cleaned, candidates);
    }

    private String cleanOcrText(String text) {
        if (text == null) return "";
        return text.replaceAll("[^가-힣a-zA-Z0-9\\s-]", " ")
            .replaceAll("\\s+", " ")
            .trim();
    }
}
