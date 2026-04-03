package com.example.error_code_manager.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * DTO for creating / updating an ErrorCode.
 * Added: @NotBlank on errorCodeId; @Size limits on long text fields.
 */
@Data
public class ErrorCodeDTO {

    private Integer id;

    @NotBlank(message = "errorCodeId must not be blank")
    @Size(max = 500, message = "errorCodeId must not exceed 500 characters")
    private String errorCodeId;

    @Size(max = 2000)
    private String conditionId;

    @Size(max = 2000)
    private String component;

    @Size(max = 2000)
    private String severity;

    @Size(max = 10, message = "callhome must be 'YES' or 'NO'")
    private String callhome;

    @Size(max = 2000)
    private String alertName;

    @Size(max = 2000)
    private String description;

    @Size(max = 2000)
    private String rca;

    @Size(max = 2000)
    private String correctiveAction;

    @Size(max = 2000)
    private String eventSource;

    @Size(max = 2000)
    private String alertType;
}
