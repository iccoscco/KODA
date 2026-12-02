package com.yisus.store_backend.cliente.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Crear o editar un cliente. El documento no se cambia al editar. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ClienteRequest {
    /** Solo al crear: 1 DNI, 4 carnet de extranjería, 6 RUC, 7 pasaporte. */
    private String docType;
    /** Solo al crear. */
    private String numero;

    @NotBlank(message = "El nombre es obligatorio")
    @Size(max = 255)
    private String nombre;

    @Email(message = "Correo no válido")
    @Size(max = 255)
    private String email;

    @Size(max = 30)
    @Pattern(regexp = "^[0-9+()\\-\\s]*$", message = "El teléfono solo admite números, espacios, +, - y paréntesis")
    private String telefono;

    @Size(max = 30)
    @Pattern(regexp = "^[0-9+()\\-\\s]*$", message = "El teléfono solo admite números, espacios, +, - y paréntesis")
    private String telefono2;

    @Size(max = 255)
    private String direccion;

    @Size(max = 1000)
    private String notas;
}
