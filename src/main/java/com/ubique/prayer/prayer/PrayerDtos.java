package com.ubique.prayer.prayer;

import jakarta.validation.constraints.*;
import java.time.*;
import java.util.*;

public final class PrayerDtos {
    private PrayerDtos() {}
    public enum FeedScope { GROUP, INTERCESSION }
    public enum PostStatus { OPEN, ANSWERED }
    public enum GroupType { CELL, MINISTRY }
    public enum Visibility { PRIVATE, UNIT_LEADERS, UNIT_MEMBERS, INTERCESSION }
    public enum Term {
        SHORT(60), MEDIUM(182), LONG(365);
        final int days;
        Term(int days) { this.days = days; }
    }
    public enum UpdateType { ANSWER, NOTE }
    public record WriteRequest(
        @NotBlank @Size(max = 40) String title,
        @NotNull @Size(max = 1000) String body,
        @NotEmpty @Size(max = 7) Set<@NotBlank String> categories,
        @NotNull @Size(max = 40) String otherCategory,
        @NotNull Term term, @NotNull Visibility visibility,
        @Positive Long targetUnitId,
        @PositiveOrZero Long version,
        boolean confirmAudienceExpansion) {}
    public record HeartRequest(@NotBlank @Size(max = 300) String message) {}
    public record UpdateRequest(@NotNull UpdateType type, @NotBlank @Size(max = 500) String content) {}
    public record Data<T>(T data) {}
    public record Page<T>(List<T> items, long total, int page, int size) {}
    public record Group(long id, String name, String type) {}
    public record Options(List<String> categories, List<Term> terms, List<Visibility> visibilities,
                          List<Group> groups, boolean intercessionAvailable, ViewerProfile viewer, List<Group> feedGroups) {}
    public record ViewerProfile(long userId, String name, String navigationRole, boolean canViewIntercession) {}
    public record CellSummary(long id, String name, long members, long prayers, long prayedThisWeek, long answered) {}
    public record CellMember(long userId, String name, String role, long prayers) {}
    public record Author(long id, String name) {}
    public record Post(long id, String title, String body, Set<String> categories, String otherCategory,
                       String term, String visibility, Long targetUnitId, String group,
                       String status, Author author, boolean isMine, Instant createdAt, Instant updatedAt,
                       LocalDate endsOn, long daysRemaining, long prayerCount, boolean hasPrayed,
                       boolean prayedToday, Long heartCount, long version) {}
    public record Detail(Post post, List<Update> updates) {}
    public record Update(long id, String type, String content, Instant createdAt) {}
    public record Heart(long id, Author sender, String group, String message, Instant createdAt) {}
    public record PrayerResult(boolean added, boolean prayedToday, long prayerCount, LocalDate prayedOn) {}
    public record AnswerNews(long count, List<Post> items) {}
}
