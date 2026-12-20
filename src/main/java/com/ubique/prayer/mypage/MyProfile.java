package com.ubique.prayer.mypage;

import java.util.List;

public record MyProfile(String name, String baseRole, List<Membership> memberships) {
    public record Membership(String unitId, String name, String unitType, List<String> roleCodes) { }
}
