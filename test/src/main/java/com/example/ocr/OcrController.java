package com.example.ocr;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@RestController
@RequestMapping("/api/ocr")
@RequiredArgsConstructor
public class OcrController {

    private final OcrService ocrService;

    @PostMapping("/extract")
    public OcrResponse extract(@RequestParam("file") MultipartFile file) throws IOException {
        String text = ocrService.extractText(file);
        return new OcrResponse(text);
    }

    public record OcrResponse(String extractedText) {
    }
}