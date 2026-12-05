package com.yo.elderlycarebooking.domain.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.math.BigDecimal;
import java.sql.Timestamp;

@Entity
@Table(name = "care_logs")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CareLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "log_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_id", nullable = false, updatable = false)
    private Booking booking;

    @Column(name = "blood_pressure_sys")
    private Integer bloodPressureSys;

    @Column(name = "blood_pressure_dia")
    private Integer bloodPressureDia;

    @Column(name = "heart_rate")
    private Integer heartRate;

    @Column(name = "temperature", precision = 4, scale = 1)
    private BigDecimal temperature;

    @Column(name = "meals_intake", length = 50)
    private String mealsIntake;

    @Column(name = "medications_given", columnDefinition = "TEXT")
    private String medicationsGiven;

    @Column(name = "caregiver_notes", columnDefinition = "TEXT")
    private String caregiverNotes;

    @Column(name = "recorded_at", updatable = false)
    private Timestamp recordedAt;
}

