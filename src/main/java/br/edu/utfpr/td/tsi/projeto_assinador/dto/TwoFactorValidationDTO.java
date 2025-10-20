package br.edu.utfpr.td.tsi.projeto_assinador.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * DTO for validating 2FA codes.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TwoFactorValidationDTO {
    
    @NotNull(message = "Código é obrigatório")
    @Min(value = 100000, message = "Código deve ter 6 dígitos")
    @Max(value = 999999, message = "Código deve ter 6 dígitos")
    private Integer code;
}
