package com.applyflow.profile_service.entities;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@AllArgsConstructor
@NoArgsConstructor
@Table(
        name = "education_entries",
        indexes = {
                @Index(name = "idx_education_entries_profile_id", columnList = "profile_id")
        }
)
public class EducationEntryEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "profile_id",
            nullable = false,
            updatable = false,
            foreignKey = @ForeignKey(name = "fk_education_entries_profile")
    )
    private CandidateProfileEntity profile;

    @NotBlank
    @Size(max = 150)
    @Column(name = "degree", nullable = false, length = 150)
    private String degree;

    @Size(max = 150)
    @Column(name = "field", length = 150)
    private String field;

    @NotBlank
    @Size(max = 200)
    @Column(name = "institution", nullable = false, length = 200)
    private String institution;

    @Column(name = "cgpa", precision = 5, scale = 2)
    private BigDecimal cgpa;

    @Column(name = "percentage", precision = 5, scale = 2)
    private BigDecimal percentage;

    @Column(name = "scale", precision = 5, scale = 2)
    private BigDecimal scale;

    @Column(name = "start_year")
    private LocalDateTime startYear;

    @Column(name = "end_year")
    private LocalDateTime endYear;
}