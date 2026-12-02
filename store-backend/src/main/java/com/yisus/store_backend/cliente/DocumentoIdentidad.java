package com.yisus.store_backend.cliente;

import java.util.Locale;
import java.util.Set;

/**
 * Documentos de identidad de clientes (catálogo 06 SUNAT):
 * 1 DNI (8 dígitos), 4 carnet de extranjería y 7 pasaporte (hasta 12 letras/números), 6 RUC (11 dígitos).
 */
public final class DocumentoIdentidad {

    public static final Set<String> TIPOS = Set.of("1", "4", "6", "7");

    private DocumentoIdentidad() {}

    public static String normalizar(String numero) {
        return numero == null ? "" : numero.trim().toUpperCase(Locale.ROOT);
    }

    /** true si identifica a una persona concreta (no "clientes varios"). */
    public static boolean identifica(String docType, String numero) {
        return docType != null && TIPOS.contains(docType)
                && numero != null && !numero.isBlank() && !"-".equals(numero) && !"00000000".equals(numero);
    }

    /** @throws IllegalArgumentException con un mensaje para el usuario si el número no es válido. */
    public static void validar(String docType, String numero) {
        switch (docType == null ? "" : docType) {
            case "1" -> {
                if (!numero.matches("\\d{8}")) throw new IllegalArgumentException("El DNI debe tener 8 dígitos.");
            }
            case "4" -> {
                if (!numero.matches("[A-Z0-9]{1,12}")) {
                    throw new IllegalArgumentException("El carnet de extranjería tiene hasta 12 caracteres (letras y números).");
                }
            }
            case "7" -> {
                if (!numero.matches("[A-Z0-9]{1,12}")) {
                    throw new IllegalArgumentException("El pasaporte tiene hasta 12 caracteres (letras y números).");
                }
            }
            case "6" -> {
                if (!numero.matches("\\d{11}")) throw new IllegalArgumentException("El RUC debe tener 11 dígitos.");
            }
            default -> throw new IllegalArgumentException("Tipo de documento no válido: " + docType);
        }
    }
}
