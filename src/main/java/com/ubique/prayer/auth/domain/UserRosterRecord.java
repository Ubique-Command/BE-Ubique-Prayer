package com.ubique.prayer.auth.domain;

import java.time.LocalDate;

public record UserRosterRecord(
        String userName,
        String userNameSuffix,
        String phoneNumber,
        LocalDate birth,
        String gender
) { }
