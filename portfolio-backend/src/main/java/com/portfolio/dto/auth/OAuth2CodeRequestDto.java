package com.portfolio.dto.auth;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class OAuth2CodeRequestDto {
    @NotBlank(message = "Code is mandatory")
    private String code;
}
