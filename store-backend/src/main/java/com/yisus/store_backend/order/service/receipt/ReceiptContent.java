package com.yisus.store_backend.order.service.receipt;

import java.math.BigDecimal;
import java.time.ZonedDateTime;
import java.util.List;

/**
 * Datos ya resueltos del impreso (nota de venta, boleta o factura), compartidos por el
 * PDF y por la impresión térmica directa para que ambos salgan idénticos.
 */
public record ReceiptContent(
        /** true para boleta/factura (SUNAT); false para nota de venta interna. */
        boolean electronic,
        /** Ej. "BOLETA DE VENTA ELECTRÓNICA" o "NOTA DE VENTA". */
        String title,
        /** Ej. "B001-00000001". */
        String number,
        String issuerName,
        String issuerRuc,
        List<String> issuerAddressLines,
        String clientName,
        /** "D.N.I.", "R.U.C." o "DOC.". */
        String clientDocLabel,
        String clientDocNumber,
        ZonedDateTime issuedAt,
        String attendedBy,
        List<Item> items,
        /** Solo documentos electrónicos: desglose de impuestos. */
        BigDecimal gravada,
        BigDecimal igv,
        BigDecimal total,
        String totalEnLetras,
        List<Payment> payments,
        /** Contenido del QR de SUNAT; null si no aplica. */
        String qrData,
        List<String> footerLines) {

    public record Item(String quantity, String description, BigDecimal unitPrice, BigDecimal total) {}

    public record Payment(String method, BigDecimal amount) {}
}
