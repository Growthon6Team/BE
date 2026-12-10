package com.growthon.shimpyogi.global.config;

import com.growthon.shimpyogi.global.error.BusinessException;
import com.growthon.shimpyogi.global.error.ErrorCode;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

@Component
public class TmapQuotaGuard {

    private static final int DAILY_SAFE_LIMIT = 900;
    private final AtomicReference<LocalDate> currentDate = new AtomicReference<>(LocalDate.now());
    private final AtomicInteger dailyCount = new AtomicInteger(0);

    public void checkAndIncrement() {
        LocalDate today = LocalDate.now();
        if (!today.equals(currentDate.get())) {
            currentDate.set(today);
            dailyCount.set(0);
        }
        if (dailyCount.incrementAndGet() > DAILY_SAFE_LIMIT) {
            throw new BusinessException(
                ErrorCode.EXTERNAL_API_ERROR,
                "일일 경로 탐색 한도에 도달했습니다. 내일 다시 이용해 주세요."
            );
        }
    }
}
