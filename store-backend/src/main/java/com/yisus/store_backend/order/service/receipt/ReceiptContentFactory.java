package com.yisus.store_backend.order.service.receipt;

import com.yisus.store_backend.order.dto.OrderDTO;
import com.yisus.store_backend.order.dto.OrderItemDTO;
import com.yisus.store_backend.order.dto.PaymentDTO;
import com.yisus.store_backend.storeconfig.model.StoreConfig;
import com.yisus.store_backend.storeconfig.service.StoreConfigService;
import com.yisus.store_backend.sunat.config.SunatProperties;
import com.yisus.store_backend.sunat.dto.ComprobanteDTO;
import com.yisus.store_backend.sunat.model.DocumentType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Arma el contenido del impreso. Para boleta y factura el emisor es el de SUNAT (el mismo RUC
 * y razón social del XML); para la nota de venta interna se usan los datos de la tienda.
 */
@Component
@RequiredArgsConstructor
public class ReceiptContentFactory {

    private static final ZoneId LIMA = ZoneId.of("America/Lima");

    private final StoreConfigService storeConfigService;
    private final SunatProperties props;

    public ReceiptContent build(OrderDTO order) {
        StoreConfig cfg = storeConfigService.getRawConfig();
        ComprobanteDTO c = order.getComprobante();
        DocumentType tipo = c != null ? c.getTipoDoc() : DocumentType.RECIBO;
        boolean electronic = tipo != DocumentType.RECIBO;

        String title = switch (tipo) {
            case FACTURA -> "FACTURA ELECTRÓNICA";
            case BOLETA -> "BOLETA DE VENTA ELECTRÓNICA";
            case RECIBO -> "NOTA DE VENTA";
        };
        String number = c != null ? c.getNumero() : String.format("NV-%06d", order.getId());

        // ── Emisor ──
        String issuerName;
        String issuerRuc;
        List<String> address = new ArrayList<>();
        String sedeNombre = notBlank(order.getSedeNombre()) ? order.getSedeNombre().trim() : null;
        String sedeDireccion = notBlank(order.getSedeDireccion()) ? order.getSedeDireccion().trim() : null;
        if (electronic) {
            // Una sola razón social y RUC (el de SUNAT) para todas las sedes.
            issuerName = props.getIssuerName();
            issuerRuc = props.getIssuerRuc();
            String fiscal = props.getIssuerAddress();
            if (sedeDireccion != null && !sedeDireccion.equalsIgnoreCase(fiscal)) {
                // SUNAT: domicilio fiscal + dirección del establecimiento donde se emite.
                address.add("DOMICILIO FISCAL: " + fiscal);
                address.add((sedeNombre != null ? sedeNombre : "ESTABLECIMIENTO") + ": " + sedeDireccion);
            } else {
                address.add(fiscal);
                if (sedeNombre != null) address.add(sedeNombre);
            }
        } else {
            issuerName = notBlank(cfg.getStoreName()) ? cfg.getStoreName().trim() : "Mi tienda";
            issuerRuc = notBlank(cfg.getStoreRuc()) ? cfg.getStoreRuc().trim() : null;
            if (sedeDireccion != null) {
                // Nota de venta: la dirección de la sede donde se vendió.
                address.add((sedeNombre != null ? sedeNombre + ": " : "") + sedeDireccion);
            } else {
                if (notBlank(cfg.getStoreAddress())) {
                    for (String line : cfg.getStoreAddress().split("\\R")) {
                        if (!line.isBlank()) address.add(line.trim());
                    }
                }
                if (sedeNombre != null) address.add(sedeNombre);
            }
        }

        // ── Cliente ──
        String clientName = order.getShippingAddress() != null && notBlank(order.getShippingAddress().getFullName())
                ? order.getShippingAddress().getFullName().trim() : "CLIENTES VARIOS";
        String docLabel = null;
        String docNumber = null;
        if (c != null) {
            if (notBlank(c.getClienteNombre())) clientName = c.getClienteNombre();
            docLabel = switch (String.valueOf(c.getClienteTipoDoc())) {
                case "1" -> "D.N.I.";
                case "6" -> "R.U.C.";
                case "4" -> "CARNET EXT.";
                case "7" -> "PASAPORTE";
                default -> null;
            };
            docNumber = c.getClienteNumero();
            if (docNumber == null || docNumber.equals("-")) {
                docLabel = null;
                docNumber = null;
            }
        }

        // ── Fecha (la BD guarda UTC; el impreso va en hora de Lima) ──
        ZonedDateTime issuedAt = order.getCreatedAt() != null
                ? order.getCreatedAt().atZone(ZoneOffset.UTC).withZoneSameInstant(LIMA)
                : ZonedDateTime.now(LIMA);

        // ── Ítems y pagos ──
        List<ReceiptContent.Item> items = new ArrayList<>();
        if (order.getOrderItems() != null) {
            for (OrderItemDTO i : order.getOrderItems()) {
                items.add(new ReceiptContent.Item(
                        String.valueOf(i.getQuantity()),
                        i.getProductName() != null ? i.getProductName() : "—",
                        i.getUnitPrice(), i.getTotalPrice()));
            }
        }
        List<ReceiptContent.Payment> payments = new ArrayList<>();
        if (order.getPayments() != null) {
            for (PaymentDTO p : order.getPayments()) {
                payments.add(new ReceiptContent.Payment(translateMethod(p.getMethod().name()), p.getAmount()));
            }
        }

        BigDecimal total = order.getTotal() != null ? order.getTotal() : BigDecimal.ZERO;
        BigDecimal igv = c != null && c.getIgv() != null ? c.getIgv() : BigDecimal.ZERO;
        BigDecimal gravada = c != null && c.getSubtotal() != null ? c.getSubtotal() : total;

        String qr = null;
        if (electronic) {
            // Formato SUNAT: RUC | tipo | serie | correlativo | IGV | total | fecha | tipo doc cliente | nro doc cliente |
            qr = String.join("|",
                    issuerRuc, tipo.getSunatCode(), c.getSerie(), String.valueOf(c.getCorrelativo()),
                    igv.setScale(2, RoundingMode.HALF_UP).toPlainString(),
                    total.setScale(2, RoundingMode.HALF_UP).toPlainString(),
                    c.getFechaEmision() != null ? c.getFechaEmision().toString() : issuedAt.toLocalDate().toString(),
                    c.getClienteTipoDoc() != null ? c.getClienteTipoDoc() : "0",
                    c.getClienteNumero() != null ? c.getClienteNumero() : "-") + "|";
        }

        List<String> footer = new ArrayList<>();
        if (electronic) {
            footer.add("\"GRACIAS POR SU PREFERENCIA\"");
            footer.add("Representación impresa de la " + title + ".");
            footer.add("Puede consultar este documento en www.sunat.gob.pe con su clave SOL.");
            if (notBlank(props.getEnvironmentLabel())) {
                footer.add(props.getEnvironmentLabel());
            }
        } else {
            footer.add("GRACIAS POR SU PREFERENCIA");
            footer.add("Documento: Nota de Venta");
            footer.add("Uso: Constancia interna");
            footer.add("No enviada a SUNAT");
        }

        return new ReceiptContent(
                electronic, title, number, issuerName, issuerRuc, address,
                clientName, docLabel, docNumber, issuedAt,
                notBlank(order.getUserName()) ? order.getUserName().trim() : null,
                items, gravada, igv, total, MontoEnLetras.convertir(total), payments, qr, footer);
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }

    private static String translateMethod(String method) {
        return switch (method) {
            case "CASH" -> "Efectivo";
            case "YAPE" -> "Yape";
            case "PLIN" -> "Plin";
            case "TRANSFER" -> "Transferencia";
            case "CARD" -> "Tarjeta";
            default -> method;
        };
    }
}
