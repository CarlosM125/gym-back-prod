package com.example.gymbackend.util;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

public final class AppTime {

    public static final ZoneId DEFAULT_ZONE = ZoneId.of("America/Guayaquil");

    private AppTime() {}

    public static LocalDate today() {
        return LocalDate.now(DEFAULT_ZONE);
    }

    public static LocalDateTime now() {
        return LocalDateTime.now(DEFAULT_ZONE);
    }

    public static ZoneId resolveZone(String timezone) {
        if (timezone != null && !timezone.isBlank()) {
            try {
                return ZoneId.of(timezone);
            } catch (Exception ignored) {}
        }
        return DEFAULT_ZONE;
    }
}
