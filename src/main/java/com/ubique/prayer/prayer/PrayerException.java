package com.ubique.prayer.prayer;

import org.springframework.http.HttpStatus;

class PrayerException extends RuntimeException {
    final HttpStatus status;
    final String code;
    PrayerException(HttpStatus status, String code, String message) {
        super(message); this.status = status; this.code = code;
    }
    static PrayerException notFound() {
        return new PrayerException(HttpStatus.NOT_FOUND, "PRAYER_NOT_FOUND", "기도제목을 찾을 수 없어요.");
    }
    static PrayerException bad(String message) {
        return new PrayerException(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", message);
    }
}
