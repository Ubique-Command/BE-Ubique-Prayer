package com.ubique.prayer.communityunit.domain;

public enum UnitType {
    NEWCOMER(0),    // 새가족
    CELL(1),        // 셀
    MINISTRY(2),    // 목회자
    INTERCESSION(3),// 중보기도
    TEAM(4),        // 팀
    ;

    private final int code;

    UnitType(int code) {
        this.code = code;
    }

    public int getCode() {
        return code;
    }

    public static UnitType fromCode(int code) {
        for (UnitType value : values()) {
            if (value.code == code) return value;
        }
        throw new IllegalArgumentException("Unknown UnitType code: " + code);
    }
}
