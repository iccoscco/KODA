export type OrderStatus =
    | "PENDING"
    | "PAID"
    | "SHIPPED"
    | "DELIVERED"
    | "CANCELLED";

export type PaymentMethod = "YAPE" | "PLIN" | "CASH" | "TRANSFER" | "CARD";

export type PaymentStatus = "PENDING" | "COMPLETED" | "FAILED";

export type DocumentType = "RECIBO" | "BOLETA" | "FACTURA";

export type ComprobanteStatus =
    | "RECIBO_INTERNO"
    | "PENDIENTE_SUNAT"
    | "PENDIENTE_RESUMEN"
    | "ENVIADO_RESUMEN"
    | "ACEPTADO"
    | "RECHAZADO"
    | "ANULACION_PENDIENTE"
    | "ANULACION_RECHAZADA"
    | "ANULADO";

export interface Comprobante {
    id: number;
    orderId: number;
    tipoDoc: DocumentType;
    /** Serie-correlativo, ej. F001-00000001 */
    numero: string;
    estado: ComprobanteStatus;
    clienteTipoDoc?: string | null;
    clienteNumero?: string | null;
    clienteNombre?: string | null;
    subtotal: number;
    igv: number;
    total: number;
    codigoSunat?: string | null;
    descripcionSunat?: string | null;
    tieneXml: boolean;
    tieneCdr: boolean;
    fechaEmision?: string;
    createdAt?: string;
}

export interface ClientDocument {
    /** "0" sin documento, "1" DNI, "6" RUC */
    docType: string;
    docNumber: string;
    name: string;
}

export interface OrderItem {
    id: number;
    orderId: number;
    productId: number;
    productName: string;
    /** Ruta relativa; combinar con base API para URL absoluta. */
    imageUrl?: string | null;
    quantity: number;
    unitPrice: number;
    purchasePrice?: number;
    /** true si el costo no es el congelado al vender (histórico/backfill). */
    profitEstimated?: boolean;
    totalPrice: number;
    createdAt: string;
    updatedAt: string;
}

export interface Payment {
    id: number;
    orderId: number;
    method: PaymentMethod;
    status: PaymentStatus;
    amount: number;
    paidAt: string | null;
    createdAt: string;
    updatedAt: string;
}

export interface ShippingAddress {
    id: number;
    orderId: number;
    fullName: string;
    address?: string | null;
    city?: string | null;
    phone?: string | null;
    createdAt: string;
    updatedAt: string;
}

export interface Sale {
    id: number;
    userId: number;
    userName: string;
    status: OrderStatus;
    total: number;
    orderItems: OrderItem[];
    payments: Payment[];
    shippingAddress: ShippingAddress | null;
    /** Recibo, boleta o factura asociada a la venta. */
    comprobante?: Comprobante | null;
    createdAt: string;
    updatedAt: string;
}

export interface OrderItemCreate {
    productId: number;
    quantity: number;
    customUnitPrice?: number;
}

export interface ShippingAddressCreate {
    fullName: string;
    address?: string;
    city?: string;
    phone?: string;
}

export interface PaymentCreate {
    method: PaymentMethod;
    amount: number;
}

export interface CreateSale {
    userId: number;
    orderItems: OrderItemCreate[];
    shippingAddress: ShippingAddressCreate;
    payments: PaymentCreate[];
    /** Obligatorio si hay más de una sesión de caja abierta. */
    cashRegisterId?: number;
    /** Por defecto RECIBO (sin SUNAT). */
    documentType?: DocumentType;
    client?: ClientDocument;
}

export interface OrderStatusUpdate {
    status: OrderStatus;
}
