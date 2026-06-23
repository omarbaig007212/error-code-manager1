package com.example.error_code_manager.entity;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import jakarta.persistence.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

@Entity
@Table(name = "error_codes", indexes = {
    @Index(name = "idx_error_code_id", columnList = "errorCodeId"),
    @Index(name = "idx_condition_id",  columnList = "conditionId"),
    @Index(name = "idx_component",     columnList = "component")
})
@Getter
@Setter
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@ToString(exclude = "versions")
public class ErrorCode {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @EqualsAndHashCode.Include
    private Integer id;

    // ── Core identification ───────────────────────────────────────────────────
    @Column(length = 500)
    private String errorCodeId;

    @Column(length = 500)
    private String conditionId;

    @Column(length = 50)
    private String eventCode;

    // ── Classification ────────────────────────────────────────────────────────
    @Column(length = 2000)
    private String component;

    @Column(length = 2000)
    private String severity;

    @Column(length = 50)
    private String callhome;

    @Column(length = 2000)
    private String eventSource;

    @Column(length = 2000)
    private String alertType;

    @Column(length = 10)
    private String obsoleteEvent;

    @Column(length = 10)
    private String defaultEvent;

    // ── Timing / threshold ────────────────────────────────────────────────────
    @Column(length = 20)
    private String resendTimeout;

    @Column(length = 20)
    private String thresholdCount;

    @Column(length = 20)
    private String thresholdInterval;

    // ── Alert content ─────────────────────────────────────────────────────────
    @Column(length = 2000)
    private String alertName;

    @Column(length = 2000)
    private String description;

    @Column(length = 2000)
    private String internalDescription;

    @Column(length = 500)
    private String formatString;

    @Column(length = 500)
    private String arguments;

    // ── Resolution ────────────────────────────────────────────────────────────
    @Column(length = 2000)
    private String rca;

    @Column(length = 2000)
    private String internalRca;

    @Column(length = 2000)
    private String correctiveAction;

    @Column(length = 2000)
    private String internalRemedy;

    // ── Relationship ──────────────────────────────────────────────────────────
    @ManyToMany(mappedBy = "errorCodes", cascade = {CascadeType.MERGE, CascadeType.PERSIST})
    @JsonIgnoreProperties("errorCodes")
    private List<Version> versions = new ArrayList<>();
}
