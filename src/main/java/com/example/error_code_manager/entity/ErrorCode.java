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
// Identity-based equals/hashCode — avoids the infinite recursion that @Data
// would cause over the bidirectional 'versions' relationship.
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@ToString(exclude = "versions")
public class ErrorCode {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @EqualsAndHashCode.Include
    private Integer id;

    // Business identifier — NOT unique; the same code can appear in multiple versions.
    // Data max observed: 366 chars.
    @Column(length = 500)
    private String errorCodeId;

    @Column(length = 2000)
    private String conditionId;

    @Column(length = 2000)
    private String component;

    @Column(length = 2000)
    private String severity;

    @Column(length = 50)
    private String callhome;

    @Column(length = 2000)
    private String alertName;

    @Column(length = 2000)
    private String description;

    @Column(length = 2000)
    private String rca;

    @Column(length = 2000)
    private String correctiveAction;

    @Column(length = 2000)
    private String eventSource;

    @Column(length = 2000)
    private String alertType;

    @ManyToMany(mappedBy = "errorCodes", cascade = {CascadeType.MERGE, CascadeType.PERSIST})
    @JsonIgnoreProperties("errorCodes")
    private List<Version> versions = new ArrayList<>();
}
