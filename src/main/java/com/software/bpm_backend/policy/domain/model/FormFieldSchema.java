package com.software.bpm_backend.policy.domain.model;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FormFieldSchema {

    @JsonAlias({"FieldName", "field_name"})
    private String fieldName;

    @JsonAlias({"Description", "field_description"})
    private String description;

    @JsonAlias({"FieldType", "field_type"})
    private FormFieldType fieldType;

    /** Indica si el campo es obligatorio para el funcionario. */
    @Builder.Default
    private boolean required = false;

    /** Solo aplica para fieldType == DROPDOWN. */
    @Builder.Default
    @JsonAlias({"Options", "field_options"})
    @JsonSetter(nulls = Nulls.AS_EMPTY)
    private List<String> options = new ArrayList<>();
}
