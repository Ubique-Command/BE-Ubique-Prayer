package com.ubique.prayer.prayer;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import org.hibernate.annotations.BatchSize;

@Entity
@Table(name = "prayer_posts")
class PrayerPost {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "prayer_id")
    Long id;
    @Column(name = "author_id", nullable = false) long authorId;
    @Column(nullable = false, length = 200) String title;
    @Column(nullable = false, columnDefinition = "text") String content;
    @Column(nullable = false, length = 20) String visibility;
    @Column(name = "target_unit_id") Long targetUnitId;
    @Column(name = "intercession_unit_id") Long intercessionUnitId;
    @Column(nullable = false, length = 20) String status = "OPEN";
    @Column(name = "answered_at") Instant answeredAt;
    @Column(name = "deleted_at") Instant deletedAt;
    @Column(name = "created_at", nullable = false) Instant createdAt;
    @Column(name = "updated_at", nullable = false) Instant updatedAt;
    @Column(nullable = false, length = 10) String term;
    @Column(name = "other_category", nullable = false, length = 40) String otherCategory;
    @Column(name = "ends_on", nullable = false) LocalDate endsOn;
    @Version long version;
    @ElementCollection @CollectionTable(name = "prayer_post_categories", joinColumns = @JoinColumn(name = "prayer_id"))
    @Column(name = "category", length = 20) @BatchSize(size = 50)
    Set<String> categories = new LinkedHashSet<>();
    protected PrayerPost() {}
}
