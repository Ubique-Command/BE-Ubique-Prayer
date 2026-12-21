package com.ubique.prayer.auth.domain;

import java.time.LocalDate;
import java.time.OffsetDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

@Entity
@Table(name = "users")
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "user_id")
    private Long userId;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "name_suffix", length = 10)
    private String nameSuffix;

    @Column(name = "email", nullable = false, length = 320)
    private String email;

    @Column(name = "birth")
    private LocalDate birth;

    @Column(name = "phone_number", nullable = false, length = 11)
    private String phoneNumber;

    @Column(name = "base_role_id", nullable = false)
    private Long baseRoleId;

    @Column(name = "status", nullable = false, length = 20)
    private String status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected User() { }

    public User(String name, String email, LocalDate birth, String phoneNumber, Long baseRoleId) {
        this(name, null, email, birth, phoneNumber, baseRoleId);
    }

    public User(String name, String nameSuffix, String email, LocalDate birth, String phoneNumber, Long baseRoleId) {
        this.name = name;
        this.nameSuffix = nameSuffix;
        this.email = email;
        this.birth = birth;
        this.phoneNumber = phoneNumber;
        this.baseRoleId = baseRoleId;
        this.status = "ACTIVE";
    }

    @PrePersist
    protected void onCreate() {
        OffsetDateTime now = OffsetDateTime.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = OffsetDateTime.now();
    }

    public Long getUserId() { return userId; }
    public String getName() { return name; }
    public String getNameSuffix() { return nameSuffix; }
    public String getEmail() { return email; }
    public LocalDate getBirth() { return birth; }
    public String getPhoneNumber() { return phoneNumber; }
    public Long getBaseRoleId() { return baseRoleId; }
    public String getStatus() { return status; }

    public Object getUnitId() {
        return null;
    }
}


