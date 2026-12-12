package com.applyflow.profile_service.entities;

import com.applyflow.profile_service.enums.ParsingStatus;
import com.applyflow.profile_service.enums.ResumeFileType;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@AllArgsConstructor
@NoArgsConstructor
@Table(
        name = "resumes",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_resumes_storage_key", columnNames = "storage_key")
        },
        indexes = {
                @Index(name = "idx_resumes_user_id", columnList = "user_id"),
                @Index(name = "idx_resumes_user_sha256", columnList = "user_id, sha256"),
                @Index(name = "idx_resumes_parsing_status", columnList = "parsing_status")
        }
)
public class ResumeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @NotBlank
    @Size(max = 255)
    @Column(name = "file_name", nullable = false, length = 255)
    private String fileName;

    @NotBlank
    @Size(max = 512)
    @Column(name = "storage_key", nullable = false, unique = true, length = 512)
    private String storageKey;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "file_type", nullable = false, length = 20)
    private ResumeFileType fileType;

    @NotNull
    @Column(name = "file_size", nullable = false)
    private Long fileSize;

    @NotBlank
    @Size(max = 64)
    @Column(name = "sha256", nullable = false, length = 64)
    private String sha254;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "parsing_status", nullable = false, length = 30)
    private ParsingStatus parsingStatus;

    @Size(max = 30)
    @Column(name = "quota_reservation_status", length = 30)
    private String quotaReservationStatus;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount = 1;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @OneToOne(mappedBy = "resume", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private CandidateProfileEntity profile;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public void setProfile(CandidateProfileEntity profile) {
        this.profile = profile;
        if (profile != null && profile.getResume() != this) {
            profile.setResume(this);
        }
    }
}