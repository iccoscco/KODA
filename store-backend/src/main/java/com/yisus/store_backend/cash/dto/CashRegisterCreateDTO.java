package com.yisus.store_backend.cash.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Crear o editar una caja. Las series son opcionales al crear: si faltan se asignan las siguientes libres. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CashRegisterCreateDTO {
    @NotBlank(message = "El nombre de la caja es obligatorio")
    @Size(max = 120)
    private String name;

    @Pattern(regexp = "B[A-Z0-9]{3}", message = "La serie de boleta empieza con B y tiene 4 caracteres (ej. B002)")
    private String serieBoleta;

    @Pattern(regexp = "F[A-Z0-9]{3}", message = "La serie de factura empieza con F y tiene 4 caracteres (ej. F002)")
    private String serieFactura;

    @Pattern(regexp = "[A-Z0-9]{4}", message = "La serie de recibo tiene 4 caracteres en mayúsculas (ej. R002)")
    private String serieRecibo;
}
