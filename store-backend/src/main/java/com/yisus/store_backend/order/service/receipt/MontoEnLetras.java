package com.yisus.store_backend.order.service.receipt;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Monto en letras para el comprobante: "CIENTO VEINTE CON 50/100 SOLES". */
public final class MontoEnLetras {

    private static final String[] UNIDADES = {
            "", "UNO", "DOS", "TRES", "CUATRO", "CINCO", "SEIS", "SIETE", "OCHO", "NUEVE", "DIEZ",
            "ONCE", "DOCE", "TRECE", "CATORCE", "QUINCE", "DIECISEIS", "DIECISIETE", "DIECIOCHO",
            "DIECINUEVE", "VEINTE", "VEINTIUNO", "VEINTIDOS", "VEINTITRES", "VEINTICUATRO",
            "VEINTICINCO", "VEINTISEIS", "VEINTISIETE", "VEINTIOCHO", "VEINTINUEVE"};
    private static final String[] DECENAS = {
            "", "", "", "TREINTA", "CUARENTA", "CINCUENTA", "SESENTA", "SETENTA", "OCHENTA", "NOVENTA"};
    private static final String[] CENTENAS = {
            "", "CIENTO", "DOSCIENTOS", "TRESCIENTOS", "CUATROCIENTOS", "QUINIENTOS",
            "SEISCIENTOS", "SETECIENTOS", "OCHOCIENTOS", "NOVECIENTOS"};

    private MontoEnLetras() {}

    public static String convertir(BigDecimal monto) {
        BigDecimal m = (monto == null ? BigDecimal.ZERO : monto).setScale(2, RoundingMode.HALF_UP);
        long entero = m.longValue();
        int centimos = m.subtract(BigDecimal.valueOf(entero)).movePointRight(2).intValue();

        String letras;
        if (entero == 0) {
            letras = "CERO";
        } else {
            long millones = entero / 1_000_000;
            long miles = (entero % 1_000_000) / 1000;
            long cientos = entero % 1000;
            StringBuilder sb = new StringBuilder();
            if (millones > 0) {
                sb.append(millones == 1 ? "UN MILLON" : menorMil((int) millones) + " MILLONES").append(' ');
            }
            if (miles > 0) {
                sb.append(miles == 1 ? "MIL" : menorMil((int) miles) + " MIL").append(' ');
            }
            if (cientos > 0) {
                sb.append(menorMil((int) cientos));
            }
            letras = sb.toString().trim();
        }
        return letras + " CON " + String.format("%02d", centimos) + "/100 SOLES";
    }

    private static String menorMil(int n) {
        if (n == 0) return "";
        if (n == 100) return "CIEN";
        StringBuilder sb = new StringBuilder();
        int cent = n / 100;
        int resto = n % 100;
        if (cent > 0) sb.append(CENTENAS[cent]).append(' ');
        if (resto < 30) {
            sb.append(UNIDADES[resto]);
        } else {
            int dec = resto / 10;
            int uni = resto % 10;
            sb.append(DECENAS[dec]);
            if (uni > 0) sb.append(" Y ").append(UNIDADES[uni]);
        }
        return sb.toString().trim();
    }
}
