import dayjs from "dayjs";
import { Product } from "@/features/products/types/productsTypes";

/**
 * Precio unitario efectivo del producto.
 * Misma lógica que el backend: descuento del producto si está vigente.
 */
export function effectiveSalePrice(product: Product): number {
    return applyProductDiscount(product.salePrice, product);
}

/** Precio de compra del producto, redondeado a 2 decimales. */
export function effectivePurchasePrice(product: Product): number {
    return round2(product.purchasePrice);
}

function applyProductDiscount(basePrice: number, product: Product): number {
    const pct = product.discountPercentage;
    const start = product.discountStart;
    const end = product.discountEnd;
    if (pct == null || start == null || end == null) return round2(basePrice);
    const now = dayjs();
    if (now.isBefore(dayjs(start)) || now.isAfter(dayjs(end))) return round2(basePrice);
    return round2(basePrice * (1 - Number(pct) / 100));
}

function round2(n: number): number {
    return Math.round(n * 100) / 100;
}
