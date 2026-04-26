package com.software.bpm_backend.policy.application.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class SlaConfiguration {

    @JsonFormat(shape = JsonFormat.Shape.NUMBER_INT)
    private Integer days;
    @JsonFormat(shape = JsonFormat.Shape.NUMBER_INT)
    private Integer hours;
    @JsonFormat(shape = JsonFormat.Shape.NUMBER_INT)
    private Integer minutes;
}
