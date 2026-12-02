package com.yisus.store_backend.cliente.dto;

import com.yisus.store_backend.sunat.model.ComprobanteStatus;
import com.yisus.store_backend.sunat.model.DocumentType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** Historial de un cliente: sus comprobantes (con el detalle de cada compra) y lo que más compra. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ClienteHistorialDTO {
    private ClienteDTO cliente;
    private BigDecimal ticketPromedio;
    private List<Compra> compras;
    private List<ProductoComprado> productos;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Compra {
        private Long comprobanteId;
        private Long orderId;
        private DocumentType tipoDoc;
        private String numero;
        private ComprobanteStatus estado;
        private LocalDateTime fecha;
        private BigDecimal total;
        private String sedeNombre;
        private String vendedor;
        private List<Item> items;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Item {
        private String producto;
        private Integer cantidad;
        private BigDecimal precioUnitario;
        private BigDecimal total;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProductoComprado {
        private Long productId;
        private String producto;
        private long cantidad;
        private BigDecimal total;
        private int veces;
        private LocalDateTime ultimaCompra;
    }
}
