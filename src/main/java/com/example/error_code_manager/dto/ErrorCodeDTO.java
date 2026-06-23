package com.example.error_code_manager.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ErrorCodeDTO {

    private Integer id;

    // ── Core identification ───────────────────────────────────────────────────
    @NotBlank(message = "errorCodeId must not be blank")
    @Size(max = 500)
    private String errorCodeId;

    @Size(max = 500)
    private String conditionId;

    @Size(max = 50)
    private String eventCode;

    // ── Classification ────────────────────────────────────────────────────────
    @Size(max = 2000)
    private String component;

    @Size(max = 2000)
    private String severity;

    @Size(max = 50)
    private String callhome;

    @Size(max = 2000)
    private String eventSource;

    @Size(max = 2000)
    private String alertType;

    @Size(max = 10)
    private String obsoleteEvent;

    @Size(max = 10)
    private String defaultEvent;

    // ── Timing / threshold ────────────────────────────────────────────────────
    @Size(max = 20)
    private String resendTimeout;

    @Size(max = 20)
    private String thresholdCount;

    @Size(max = 20)
    private String thresholdInterval;

    // ── Alert content ─────────────────────────────────────────────────────────
    @Size(max = 2000)
    private String alertName;

    @Size(max = 2000)
    private String description;

    @Size(max = 2000)
    private String internalDescription;

    @Size(max = 500)
    private String formatString;

    @Size(max = 500)
    private String arguments;

    // ── Resolution ────────────────────────────────────────────────────────────
    @Size(max = 2000)
    private String rca;

    @Size(max = 2000)
    private String internalRca;

    @Size(max = 2000)
    private String correctiveAction;

    @Size(max = 2000)
    private String internalRemedy;
}
