package com.yisus.store_backend.peruapi;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Resultado de buscar un cliente por DNI o RUC. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ClientLookupDTO {
    private boolean ok;
    /** true si se encontró en ventas anteriores (no se consultó PeruAPI). */
    private boolean local;
    /** Id del cliente registrado (si existe en la sede). */
    private Long clienteId;
    private String email;
    private String telefono;
    /** "1" DNI o "6" RUC. */
    private String docType;
    private String numero;
    /** Nombre completo (DNI) o razón social (RUC). */
    private String nombre;
    /** Solo RUC. */
    private String direccion;
    /** Solo RUC: ACTIVO, BAJA DE OFICIO, ... */
    private String estado;
    /** Solo RUC: HABIDO, NO HABIDO, ... */
    private String condicion;
    /** Mensaje para mostrar cuando ok = false (o avisos del RUC). */
    private String message;
}
