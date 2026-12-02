package com.yisus.store_backend.order.service;

import com.yisus.store_backend.order.dto.OrderDTO;
import com.yisus.store_backend.order.service.receipt.ReceiptContent;
import com.yisus.store_backend.order.service.receipt.ReceiptContentFactory;
import com.yisus.store_backend.storeconfig.model.StoreConfig;
import com.yisus.store_backend.storeconfig.service.StoreConfigService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.Charset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Impresión directa en ticketera ESC/POS (48 columnas) con el mismo contenido y orden que el PDF:
 * emisor, caja con tipo de documento y número, cliente, ítems, totales, QR (boleta/factura),
 * monto en letras, forma de pago y pie.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class EscPosPrintService {

    private static final Charset CP850 = Charset.forName("CP850");
    private static final DateTimeFormatter FMT_FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final int COLS = 48;

    private static final byte[] INIT = {0x1B, 0x40};
    private static final byte[] CHARSET_PC850 = {0x1B, 0x74, 0x02};
    private static final byte[] ALIGN_LEFT = {0x1B, 0x61, 0x00};
    private static final byte[] ALIGN_CENTER = {0x1B, 0x61, 0x01};
    private static final byte[] BOLD_ON = {0x1B, 0x45, 0x01};
    private static final byte[] BOLD_OFF = {0x1B, 0x45, 0x00};
    private static final byte[] SIZE_NORMAL = {0x1D, 0x21, 0x00};
    private static final byte[] SIZE_TALL = {0x1D, 0x21, 0x01};
    private static final byte[] SIZE_BIG = {0x1D, 0x21, 0x11};

    private final StoreConfigService storeConfigService;
    private final ReceiptContentFactory contentFactory;

    public void printOrderDirect(OrderDTO order) {
        StoreConfig cfg = storeConfigService.getRawConfig();

        if (cfg.getPrinterType() == null || !cfg.getPrinterType().equals("ESC_POS_TCP")) {
            throw new RuntimeException("La impresión directa ESC/POS no está configurada o está desactivada.");
        }

        String ip = cfg.getPrinterIp();
        Integer port = cfg.getPrinterPort();

        if (ip == null || ip.isBlank() || port == null) {
            throw new RuntimeException("La IP o el puerto de la impresora no están configurados.");
        }

        byte[] payload = generateEscPosPayload(contentFactory.build(order));

        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(ip, port), 4000);
            try (OutputStream out = socket.getOutputStream()) {
                out.write(payload);
                out.flush();
            }
            log.info("Impresión directa ESC/POS enviada a {}:{} con éxito para orden {}", ip, port, order.getId());
        } catch (Exception e) {
            log.warn("Error enviando impresión directa ESC/POS a {}:{}: {}", ip, port, e.getMessage());
            throw new RuntimeException("Error al conectar con la ticketera en " + ip + ":" + port + ". Detalle: " + e.getMessage(), e);
        }
    }

    private byte[] generateEscPosPayload(ReceiptContent c) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            out.write(INIT);
            out.write(CHARSET_PC850);

            // ── Emisor ──
            out.write(ALIGN_CENTER);
            out.write(BOLD_ON);
            out.write(SIZE_TALL);
            line(out, c.issuerName().toUpperCase());
            out.write(SIZE_NORMAL);
            if (c.issuerRuc() != null) {
                line(out, "R.U.C. : " + c.issuerRuc());
            }
            for (String a : c.issuerAddressLines()) {
                for (String w : wrap(a.toUpperCase(), COLS)) line(out, w);
            }
            out.write(BOLD_OFF);
            line(out, "");

            // ── Caja del documento ──
            out.write(BOLD_ON);
            line(out, "+" + "-".repeat(COLS - 2) + "+");
            line(out, boxLine(c.title()));
            line(out, boxLine("Nº " + c.number()));
            line(out, "+" + "-".repeat(COLS - 2) + "+");
            out.write(BOLD_OFF);

            // ── Cliente ──
            out.write(ALIGN_LEFT);
            line(out, "");
            for (String w : wrap("Cliente : " + c.clientName(), COLS)) line(out, w);
            if (c.clientDocLabel() != null) {
                line(out, c.clientDocLabel() + " : " + c.clientDocNumber());
            }
            line(out, "Fecha : " + c.issuedAt().format(FMT_FECHA) + "   Moneda : SOLES");
            if (c.attendedBy() != null) {
                for (String w : wrap("Atendido por : " + c.attendedBy(), COLS)) line(out, w);
            }
            line(out, separator());

            // ── Ítems: CANT(5) PRODUCTO(23) P.U.(10) TOTAL(10) ──
            out.write(BOLD_ON);
            line(out, padRight("CANT.", 5) + padRight("PRODUCTO", 23) + padLeft("P.U.", 10) + padLeft("TOTAL", 10));
            out.write(BOLD_OFF);
            line(out, separator());
            for (ReceiptContent.Item it : c.items()) {
                List<String> desc = wrap(it.description(), 23);
                line(out, padRight(it.quantity(), 5) + padRight(desc.get(0), 23)
                        + padLeft(money(it.unitPrice()), 10) + padLeft(money(it.total()), 10));
                for (int i = 1; i < desc.size(); i++) {
                    line(out, " ".repeat(5) + desc.get(i));
                }
            }
            line(out, separator());

            // ── Totales ──
            if (c.electronic()) {
                kv(out, "Venta Gravada", "S/ " + money(c.gravada()));
                kv(out, "Total I.G.V.", "S/ " + money(c.igv()));
                out.write(BOLD_ON);
                kv(out, "Total Precio de Venta", "S/ " + money(c.total()));
                out.write(BOLD_OFF);
            } else {
                out.write(BOLD_ON);
                out.write(SIZE_TALL);
                kv(out, "TOTAL", "S/ " + money(c.total()));
                out.write(SIZE_NORMAL);
                out.write(BOLD_OFF);
            }
            line(out, separator());

            // ── Monto en letras ──
            out.write(ALIGN_CENTER);
            for (String w : wrap("SON: " + c.totalEnLetras(), COLS)) line(out, w);
            out.write(ALIGN_LEFT);
            line(out, separator());

            // ── Forma de pago ──
            line(out, "Forma de Pago : Contado");
            for (ReceiptContent.Payment p : c.payments()) {
                kv(out, p.method(), "S/ " + money(p.amount()));
            }
            line(out, "");

            // ── QR (solo boleta/factura) ──
            if (c.qrData() != null) {
                out.write(ALIGN_CENTER);
                writeQr(out, c.qrData());
                line(out, "");
            }

            // ── Pie ──
            out.write(ALIGN_CENTER);
            boolean first = true;
            for (String f : c.footerLines()) {
                if (first) out.write(BOLD_ON);
                for (String w : wrap(f, COLS)) line(out, w);
                if (first) out.write(BOLD_OFF);
                first = false;
            }
            line(out, "\n\n\n");

            // Apertura de cajón monedero y corte de papel
            out.write(new byte[]{0x1B, 0x70, 0x00, 0x19, (byte) 0xFA});
            out.write(new byte[]{0x1D, 0x56, 0x42, 0x00});

            out.flush();
            return out.toByteArray();
        } catch (Exception e) {
            log.error("Error generando payload ESC/POS: {}", e.getMessage());
            throw new RuntimeException("No se pudo construir la trama ESC/POS de la venta.", e);
        }
    }

    /** QR nativo de la ticketera (GS ( k). */
    private void writeQr(ByteArrayOutputStream out, String data) throws Exception {
        byte[] bytes = data.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        out.write(new byte[]{0x1D, 0x28, 0x6B, 0x04, 0x00, 0x31, 0x41, 0x32, 0x00}); // modelo 2
        out.write(new byte[]{0x1D, 0x28, 0x6B, 0x03, 0x00, 0x31, 0x43, 0x05});       // tamaño de módulo
        out.write(new byte[]{0x1D, 0x28, 0x6B, 0x03, 0x00, 0x31, 0x45, 0x31});       // corrección M
        int len = bytes.length + 3;
        out.write(new byte[]{0x1D, 0x28, 0x6B, (byte) (len % 256), (byte) (len / 256), 0x31, 0x50, 0x30});
        out.write(bytes);
        out.write(new byte[]{0x1D, 0x28, 0x6B, 0x03, 0x00, 0x31, 0x51, 0x30});       // imprimir
    }

    // ── Utilidades de texto ──────────────────────────────────────────────────

    private static void line(ByteArrayOutputStream out, String text) throws Exception {
        out.write((text + "\n").getBytes(CP850));
    }

    /** Etiqueta a la izquierda y valor a la derecha, ocupando las 48 columnas. */
    private static void kv(ByteArrayOutputStream out, String label, String value) throws Exception {
        String right = ": " + value;
        int space = Math.max(1, COLS - label.length() - right.length());
        line(out, label + " ".repeat(space) + right);
    }

    private static String boxLine(String text) {
        int inner = COLS - 2;
        String t = text.length() > inner ? text.substring(0, inner) : text;
        int left = (inner - t.length()) / 2;
        return "|" + " ".repeat(left) + t + " ".repeat(inner - t.length() - left) + "|";
    }

    private static String separator() {
        return "-".repeat(COLS);
    }

    private static List<String> wrap(String text, int width) {
        List<String> lines = new ArrayList<>();
        if (text == null || text.isEmpty()) {
            lines.add("");
            return lines;
        }
        StringBuilder current = new StringBuilder();
        for (String word : text.split(" ")) {
            while (word.length() > width) {
                if (current.length() > 0) {
                    lines.add(current.toString());
                    current.setLength(0);
                }
                lines.add(word.substring(0, width));
                word = word.substring(width);
            }
            if (current.length() == 0) {
                current.append(word);
            } else if (current.length() + 1 + word.length() <= width) {
                current.append(' ').append(word);
            } else {
                lines.add(current.toString());
                current.setLength(0);
                current.append(word);
            }
        }
        if (current.length() > 0) lines.add(current.toString());
        return lines;
    }

    private static String padRight(String text, int width) {
        String t = text == null ? "" : text;
        return t.length() >= width ? t.substring(0, width) : t + " ".repeat(width - t.length());
    }

    private static String padLeft(String text, int width) {
        String t = text == null ? "" : text;
        return t.length() >= width ? t.substring(0, width) : " ".repeat(width - t.length()) + t;
    }

    private static String money(BigDecimal value) {
        return value == null ? "0.00" : String.format("%.2f", value);
    }
}
