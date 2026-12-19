package com.applyflow.analytics_service.entities;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@Entity
@AllArgsConstructor
@NoArgsConstructor
@Table(
        name = "user_analytics_summary",
        indexes = {
                @Index(name = "idx_user_analytics_summary_updated_at", columnList = "updated_at")
        }
)
public class UserAnalyticsSummaryEntity {

    @Id
    @NotNull
    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Column(name = "total_jobs_detected", nullable = false)
    private int totalJobsDetected = 0;

    @Column(name = "total_saved_jobs", nullable = false)
    private int totalSavedJobs = 0;

    @Column(name = "total_job_comparisons", nullable = false)
    private int totalJobComparisons = 0;

    @Column(name = "total_application_selected", nullable = false)
    private int totalApplicationSelected = 0;

    @Column(name = "total_application_submitted", nullable = false)
    private int totalApplicationSubmitted = 0;

    @OneToMany(mappedBy = "userSummary", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<UserCompanyStatsEntity> companyStats = new ArrayList<>();

    @OneToMany(mappedBy = "userSummary", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<UserLocationStatsEntity> locationStats = new ArrayList<>();

    @OneToMany(mappedBy = "userSummary", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<UserMissingSkillStatsEntity> missingSkillStats = new ArrayList<>();

    @OneToMany(mappedBy = "userSummary", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<UserRequestedSkillStatsEntity> requestedSkillStats = new ArrayList<>();

    @OneToMany(mappedBy = "userSummary", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<UserRecentActivitiesEntity> recentActivities = new ArrayList<>();

    @NotNull
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    @PreUpdate
    protected void onSave() {
        this.updatedAt = LocalDateTime.now();
    }

    public void addCompanyStat(UserCompanyStatsEntity stat) {
        companyStats.add(stat);
        stat.setUserSummary(this);
    }

    public void removeCompanyStat(UserCompanyStatsEntity stat) {
        companyStats.remove(stat);
        stat.setUserSummary(null);
    }

    public void addLocationStat(UserLocationStatsEntity stat) {
        locationStats.add(stat);
        stat.setUserSummary(this);
    }

    public void removeLocationStat(UserLocationStatsEntity stat) {
        locationStats.remove(stat);
        stat.setUserSummary(null);
    }

    public void addMissingSkillStat(UserMissingSkillStatsEntity stat) {
        missingSkillStats.add(stat);
        stat.setUserSummary(this);
    }

    public void removeMissingSkillStat(UserMissingSkillStatsEntity stat) {
        missingSkillStats.remove(stat);
        stat.setUserSummary(null);
    }

    public void addRequestedSkillStat(UserRequestedSkillStatsEntity stat) {
        requestedSkillStats.add(stat);
        stat.setUserSummary(this);
    }

    public void removeRequestedSkillStat(UserRequestedSkillStatsEntity stat) {
        requestedSkillStats.remove(stat);
        stat.setUserSummary(null);
    }

    public void addRecentActivity(UserRecentActivitiesEntity activity) {
        recentActivities.add(activity);
        activity.setUserSummary(this);
    }

    public void removeRecentActivity(UserRecentActivitiesEntity activity) {
        recentActivities.remove(activity);
        activity.setUserSummary(null);
    }
}