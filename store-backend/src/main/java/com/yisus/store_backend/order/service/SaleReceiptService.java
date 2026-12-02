package com.yisus.store_backend.order.service;

import com.lowagie.text.*;
import com.lowagie.text.pdf.*;
import com.yisus.store_backend.order.dto.OrderDTO;
import com.yisus.store_backend.order.service.receipt.ReceiptContent;
import com.yisus.store_backend.order.service.receipt.ReceiptContentFactory;
import com.yisus.store_backend.storeconfig.model.StoreConfig;
import com.yisus.store_backend.storeconfig.service.StoreConfigService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;

import java.awt.Color;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.format.DateTimeFormatter;
import java.util.Map;

/**
 * Impreso en PDF (ticket de 88 mm) con el formato de jyza: logo y emisor arriba, caja con el
 * tipo de documento (nota de venta, boleta o factura) y su número, datos del cliente, ítems,
 * totales con QR, monto en letras, forma de pago y pie. Todo en negro y negrita para térmica.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SaleReceiptService {

    /** 88 mm en puntos: 88 × 72 / 25.4 ≈ 249.45 pt */
    private static final float PAGE_WIDTH = 88f * 72f / 25.4f;
    private static final float MARGIN_H = 8f;
    private static final float MARGIN_V = 10f;

    private static final float LOGO_MAX_W_PT = 62f;
    private static final float LOGO_MAX_H_PT = 62f;
    private static final float QR_SIZE_PT = 64f;

    private static final DateTimeFormatter FMT_FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    @Value("${file.upload-dir:uploads}")
    private String fileUploadDir;

    private final StoreConfigService storeConfigService;
    private final ReceiptContentFactory contentFactory;

    public byte[] generateReceipt(OrderDTO order) {
        ReceiptContent content = contentFactory.build(order);
        StoreConfig cfg = storeConfigService.getRawConfig();
        // Solo la nota de venta lleva el logo de la tienda: boleta/factura llevan el emisor de SUNAT.
        Image logo = content.electronic() ? null : tryLoadStoreLogo(cfg.getLogoUrl());

        try {
            // Primera pasada en una hoja muy alta solo para medir; la segunda usa el alto exacto
            // para que el ticket no tenga espacio en blanco al final.
            float tall = 6000f;
            float[] endY = new float[1];
            render(content, logo, tall, endY);
            float exact = tall - endY[0] + MARGIN_V + 18f;
            return render(content, logo, exact, null);
        } catch (Exception e) {
            throw new RuntimeException("Error generando el recibo PDF", e);
        }
    }

    private byte[] render(ReceiptContent c, Image logo, float pageHeight, float[] endYOut) throws Exception {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            Document doc = new Document(new Rectangle(PAGE_WIDTH, pageHeight), MARGIN_H, MARGIN_H, MARGIN_V, MARGIN_V);
            PdfWriter writer = PdfWriter.getInstance(doc, baos);
            doc.open();
            float cw = PAGE_WIDTH - 2 * MARGIN_H;

            Font fCompany = font(10.5f);
            Font fSub = font(8f);
            Font fDoc = font(10f);
            Font fText = font(8.8f);
            Font fHdr = font(8f);
            Font fSmall = font(7.6f);

            // ── Encabezado: logo a la izquierda, datos del emisor a la derecha ──
            PdfPTable header = table(cw, logo != null ? new float[]{0.34f, 0.66f} : new float[]{1f});
            if (logo != null) {
                Image l = Image.getInstance(logo);
                l.scaleToFit(LOGO_MAX_W_PT, LOGO_MAX_H_PT);
                PdfPCell lc = new PdfPCell(l, false);
                noBorder(lc);
                lc.setPaddingRight(4f);
                lc.setVerticalAlignment(Element.ALIGN_MIDDLE);
                header.addCell(lc);
            }
            Paragraph issuer = new Paragraph();
            issuer.setLeading(0f, 1.15f);
            issuer.add(new Chunk(c.issuerName().toUpperCase(), fCompany));
            if (c.issuerRuc() != null) issuer.add(new Chunk("\nR.U.C. : " + c.issuerRuc(), fSub));
            for (String line : c.issuerAddressLines()) {
                issuer.add(new Chunk("\n" + line.toUpperCase(), fSub));
            }
            PdfPCell ic = new PdfPCell();
            ic.addElement(issuer);
            noBorder(ic);
            ic.setVerticalAlignment(Element.ALIGN_MIDDLE);
            if (logo == null) ic.setHorizontalAlignment(Element.ALIGN_CENTER);
            if (logo == null) issuer.setAlignment(Element.ALIGN_CENTER);
            header.addCell(ic);
            doc.add(header);
            space(doc, 3f);

            // ── Caja del documento (bordes redondeados): título + número ──
            PdfPTable box = table(cw, new float[]{1f});
            Paragraph boxText = new Paragraph();
            boxText.setAlignment(Element.ALIGN_CENTER);
            boxText.setLeading(0f, 1.2f);
            boxText.add(new Chunk(c.title(), fDoc));
            boxText.add(new Chunk("\nNº " + c.number(), fDoc));
            PdfPCell bc = new PdfPCell();
            bc.addElement(boxText);
            bc.setBorder(Rectangle.NO_BORDER);
            bc.setPadding(4f);
            bc.setCellEvent(new RoundedBorder());
            box.addCell(bc);
            doc.add(box);
            space(doc, 4f);

            // ── Datos del cliente ──
            Paragraph client = new Paragraph();
            client.setLeading(0f, 1.3f);
            client.add(new Chunk("Cliente : " + c.clientName(), fText));
            if (c.clientDocLabel() != null) {
                client.add(new Chunk("\n" + c.clientDocLabel() + " : " + c.clientDocNumber(), fText));
            }
            client.add(new Chunk("\nFecha : " + c.issuedAt().format(FMT_FECHA) + "   Moneda : SOLES", fText));
            if (c.attendedBy() != null) {
                client.add(new Chunk("\nAtendido por : " + c.attendedBy(), fText));
            }
            doc.add(client);
            space(doc, 4f);

            // ── Ítems (solo líneas arriba y abajo) ──
            PdfPTable items = table(cw, new float[]{0.14f, 0.44f, 0.20f, 0.22f});
            headerCell(items, "CANT.", fHdr, Element.ALIGN_LEFT);
            headerCell(items, "PRODUCTO", fHdr, Element.ALIGN_CENTER);
            headerCell(items, "P.U.", fHdr, Element.ALIGN_RIGHT);
            headerCell(items, "TOTAL", fHdr, Element.ALIGN_RIGHT);
            for (ReceiptContent.Item it : c.items()) {
                bodyCell(items, it.quantity(), fText, Element.ALIGN_LEFT);
                bodyCell(items, it.description(), fText, Element.ALIGN_LEFT);
                bodyCell(items, money(it.unitPrice()), fText, Element.ALIGN_RIGHT);
                bodyCell(items, money(it.total()), fText, Element.ALIGN_RIGHT);
            }
            doc.add(items);
            PdfPTable closing = table(cw, new float[]{1f});
            PdfPCell cl = new PdfPCell(new Phrase(" ", font(1f)));
            cl.setBorder(Rectangle.TOP);
            cl.setBorderWidthTop(0.8f);
            cl.setPadding(0f);
            cl.setFixedHeight(2f);
            closing.addCell(cl);
            doc.add(closing);
            space(doc, 3f);

            // ── Totales + QR ──
            Image qr = c.qrData() != null ? qrImage(c.qrData()) : null;
            PdfPTable totalsWrap = table(cw, qr != null ? new float[]{0.28f, 0.72f} : new float[]{1f});
            if (qr != null) {
                PdfPCell qc = new PdfPCell(qr, false);
                noBorder(qc);
                qc.setVerticalAlignment(Element.ALIGN_MIDDLE);
                qc.setPaddingRight(3f);
                totalsWrap.addCell(qc);
            }
            PdfPTable totals = table(qr != null ? cw * 0.72f : cw, new float[]{0.62f, 0.38f});
            if (c.electronic()) {
                totalRow(totals, "Venta Gravada", "S/ " + money(c.gravada()), fText);
                totalRow(totals, "Total I.G.V.", "S/ " + money(c.igv()), fText);
                totalRow(totals, "Total Precio de Venta", "S/ " + money(c.total()), fText);
            } else {
                totalRow(totals, "TOTAL", "S/ " + money(c.total()), fDoc);
            }
            PdfPCell tc = new PdfPCell(totals);
            noBorder(tc);
            tc.setPadding(0f);
            tc.setVerticalAlignment(Element.ALIGN_MIDDLE);
            totalsWrap.addCell(tc);
            doc.add(totalsWrap);
            space(doc, 3f);

            // ── Monto en letras ──
            PdfPTable son = table(cw, new float[]{1f});
            PdfPCell sc = new PdfPCell(new Phrase("SON: " + c.totalEnLetras(), fSmall));
            sc.setBorder(Rectangle.TOP | Rectangle.BOTTOM);
            sc.setBorderWidth(0.8f);
            sc.setHorizontalAlignment(Element.ALIGN_CENTER);
            sc.setPadding(3f);
            son.addCell(sc);
            doc.add(son);
            space(doc, 3f);

            // ── Forma de pago ──
            Paragraph fp = new Paragraph("Forma de Pago : Contado", fText);
            fp.setSpacingAfter(1f);
            doc.add(fp);
            if (!c.payments().isEmpty()) {
                PdfPTable pay = table(cw, new float[]{0.62f, 0.38f});
                for (ReceiptContent.Payment p : c.payments()) {
                    totalRow(pay, p.method(), "S/ " + money(p.amount()), fText);
                }
                doc.add(pay);
            }
            space(doc, 4f);

            // ── Pie ──
            boolean first = true;
            for (String line : c.footerLines()) {
                Paragraph f = new Paragraph(line, first ? font(8.4f) : fSmall);
                f.setAlignment(Element.ALIGN_CENTER);
                f.setLeading(0f, 1.2f);
                doc.add(f);
                first = false;
            }

            if (endYOut != null) {
                endYOut[0] = writer.getVerticalPosition(false);
            }
            doc.close();
            return baos.toByteArray();
        }
    }

    // ── Helpers de maquetación ──────────────────────────────────────────────

    private static Font font(float size) {
        return FontFactory.getFont(FontFactory.HELVETICA_BOLD, size, Font.BOLD, Color.BLACK);
    }

    private static PdfPTable table(float width, float[] widths) {
        PdfPTable t = new PdfPTable(widths);
        t.setTotalWidth(width);
        t.setLockedWidth(true);
        t.setHorizontalAlignment(Element.ALIGN_LEFT);
        return t;
    }

    private static void noBorder(PdfPCell cell) {
        cell.setBorder(Rectangle.NO_BORDER);
        cell.setPadding(0f);
    }

    private static void space(Document doc, float pts) throws DocumentException {
        Paragraph p = new Paragraph(" ", font(1f));
        p.setLeading(pts);
        doc.add(p);
    }

    private static void headerCell(PdfPTable t, String text, Font f, int align) {
        PdfPCell c = new PdfPCell(new Phrase(text, f));
        c.setBorder(Rectangle.TOP | Rectangle.BOTTOM);
        c.setBorderWidth(0.8f);
        c.setHorizontalAlignment(align);
        c.setVerticalAlignment(Element.ALIGN_BOTTOM);
        c.setPaddingTop(2f);
        c.setPaddingBottom(2f);
        c.setPaddingLeft(0f);
        c.setPaddingRight(0f);
        t.addCell(c);
    }

    private static void bodyCell(PdfPTable t, String text, Font f, int align) {
        PdfPCell c = new PdfPCell(new Phrase(text, f));
        c.setBorder(Rectangle.NO_BORDER);
        c.setHorizontalAlignment(align);
        c.setVerticalAlignment(Element.ALIGN_TOP);
        c.setPaddingTop(1.5f);
        c.setPaddingBottom(1f);
        c.setPaddingLeft(0f);
        c.setPaddingRight(0f);
        t.addCell(c);
    }

    private static void totalRow(PdfPTable t, String label, String value, Font f) {
        bodyCell(t, label, f, Element.ALIGN_LEFT);
        bodyCell(t, ": " + value, f, Element.ALIGN_RIGHT);
    }

    private static String money(BigDecimal v) {
        return v == null ? "0.00" : String.format("%.2f", v);
    }

    /** QR de SUNAT. Si no se puede generar, el impreso sale sin QR en vez de fallar. */
    private Image qrImage(String data) {
        try {
            int px = 240;
            BitMatrix matrix = new QRCodeWriter().encode(data, BarcodeFormat.QR_CODE, px, px,
                    Map.of(EncodeHintType.MARGIN, 1, EncodeHintType.CHARACTER_SET, "UTF-8"));
            BufferedImage bitmap = new BufferedImage(px, px, BufferedImage.TYPE_INT_RGB);
            for (int x = 0; x < px; x++) {
                for (int y = 0; y < px; y++) {
                    bitmap.setRGB(x, y, matrix.get(x, y) ? 0x000000 : 0xFFFFFF);
                }
            }
            ByteArrayOutputStream png = new ByteArrayOutputStream();
            ImageIO.write(bitmap, "PNG", png);
            Image img = Image.getInstance(png.toByteArray());
            img.scaleToFit(QR_SIZE_PT, QR_SIZE_PT);
            return img;
        } catch (Exception e) {
            log.warn("No se pudo generar el QR del comprobante: {}", e.getMessage());
            return null;
        }
    }

    /** Borde redondeado de la caja del documento. */
    private static final class RoundedBorder implements PdfPCellEvent {
        @Override
        public void cellLayout(PdfPCell cell, Rectangle r, PdfContentByte[] canvases) {
            PdfContentByte cb = canvases[PdfPTable.LINECANVAS];
            cb.saveState();
            cb.setColorStroke(Color.BLACK);
            cb.setLineWidth(0.9f);
            cb.roundRectangle(r.getLeft() + 0.5f, r.getBottom() + 0.5f, r.getWidth() - 1f, r.getHeight() - 1f, 8f);
            cb.stroke();
            cb.restoreState();
        }
    }

    /**
     * Logo desde disco. Solo rutas bajo {@code /uploads/...} relativas a {@link #fileUploadDir}.
     * SVG u otros no soportados por iText/OpenPDF se omiten.
     */
    private Image tryLoadStoreLogo(String logoUrl) {
        if (logoUrl == null || logoUrl.isBlank()) {
            return null;
        }
        String trimmed = logoUrl.trim();
        if (!trimmed.startsWith("/uploads/")) {
            return null;
        }
        try {
            String insideUploads = trimmed.substring("/uploads/".length());
            Path uploadRoot = Paths.get(fileUploadDir).toAbsolutePath().normalize();
            Path path = uploadRoot.resolve(insideUploads).normalize();
            if (!path.startsWith(uploadRoot) || !Files.isRegularFile(path)) {
                log.warn("Logo no disponible para el recibo: {}", path);
                return null;
            }
            return Image.getInstance(Files.readAllBytes(path));
        } catch (Exception e) {
            log.warn("No se pudo cargar el logo en el recibo: {}", e.getMessage());
            return null;
        }
    }
}
