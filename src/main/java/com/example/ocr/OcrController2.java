package com.example.ocr;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@RestController
@RequestMapping("/api/ocr2")
@RequiredArgsConstructor
public class OcrController2 {

    private final GeminiOcrService geminiOcrService;

    @PostMapping("/extract")
    public OcrResponse extract(@RequestParam("file") MultipartFile file) throws IOException {
        return new OcrResponse(geminiOcrService.extractText(file));
    }

    public record OcrResponse(String extractedText) {
    }
}
