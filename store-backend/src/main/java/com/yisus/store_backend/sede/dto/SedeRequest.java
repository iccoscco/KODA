package com.yisus.store_backend.sede.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SedeRequest {

    @NotBlank(message = "El nombre es obligatorio")
    @Size(max = 120, message = "El nombre admite hasta 120 caracteres")
    private String nombre;

    @NotBlank(message = "La dirección es obligatoria: sale en los comprobantes de la sede")
    @Size(max = 255, message = "La dirección admite hasta 255 caracteres")
    private String direccion;

    @Size(max = 40)
    private String telefono;

    @NotBlank(message = "El código de establecimiento es obligatorio")
    @Pattern(regexp = "\\d{4}", message = "El código de establecimiento SUNAT tiene 4 dígitos (0000 = domicilio fiscal)")
    private String codigoEstablecimiento;

}
