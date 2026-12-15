package com.ubique.prayer.prayer;

import java.security.Principal;

/** Authentication adapters must construct this only after verifying a service token. */
public record PrayerPrincipal(long userId) implements Principal {
    public PrayerPrincipal {
        if (userId <= 0) throw new IllegalArgumentException("userId must be positive");
    }
    @Override public String getName() { return Long.toString(userId); }
}
