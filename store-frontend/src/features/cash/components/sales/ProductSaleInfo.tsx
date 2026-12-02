"use client";

import { Box, IconButton, Tooltip, Typography } from "@mui/material";
import ZoomInRoundedIcon from "@mui/icons-material/ZoomInRounded";
import { Product } from "@/features/products/types/productsTypes";
import { ProductImage } from "@/features/products/types/productsImageTypes";
import { toMediaUrl } from "@/shared/utils/mediaUrl";
import { effectiveSalePrice } from "../../utils/effectivePrice";
import { ProductImageThumb } from "@/features/products/components/productImageUi";

const imgUrl = (path: string) => toMediaUrl(path);

/** Principal primero, luego el resto por id estable */
export function sortProductImages(images: ProductImage[]): ProductImage[] {
    return [...images].sort((a, b) => {
        if (a.isMain && !b.isMain) return -1;
        if (!a.isMain && b.isMain) return 1;
        return a.id - b.id;
    });
}

export interface SaleProductInfoProps {
    product: Product;
    formatCurrency: (n: number) => string;
    unitPriceOverride?: number;
}

/**
 * Resumen del producto elegido en una línea de venta: SKU, precio y stock.
 * Las imágenes van en {@link SaleProductImages}.
 */
export function SaleProductInfo({ product, formatCurrency, unitPriceOverride }: SaleProductInfoProps) {
    const price = unitPriceOverride ?? effectiveSalePrice(product);
    const stock = product.stock ?? 0;

    return (
        <Box
            sx={{
                p: 1.5,
                borderRadius: 2,
                border: "1px solid",
                borderColor: "divider",
                bgcolor: "action.hover",
            }}
        >
            <Typography variant="body2" fontWeight={600} sx={{ wordBreak: "break-word" }}>
                {product.name}
            </Typography>
            {product.sku ? (
                <Typography variant="caption" color="text.secondary" display="block">
                    SKU: {product.sku}
                </Typography>
            ) : null}
            <Typography variant="body2" color="primary" fontWeight={700} sx={{ mt: 0.5 }}>
                {formatCurrency(price)}
            </Typography>
            <Typography variant="caption" color={stock <= 0 ? "error.main" : "text.secondary"}>
                Stock: {stock}
            </Typography>
        </Box>
    );
}

export interface SaleProductImagesProps {
    images: ProductImage[] | undefined;
    productName: string;
    onExpand: (src: string, alt: string) => void;
    /** Miniaturas secundarias (la principal usa vista grande). */
    secondaryThumbSize?: number;
}

const HERO_MIN_HEIGHT = 240;
const HERO_MAX_HEIGHT = 320;

/**
 * Vista principal grande + miniaturas con lupa (misma idea que crear/editar producto).
 */
export function SaleProductImages({
    images,
    productName,
    onExpand,
    secondaryThumbSize = 108,
}: SaleProductImagesProps) {
    const productImages = sortProductImages(images ?? []);

    if (productImages.length === 0) {
        return (
            <Box
                sx={{
                    minHeight: HERO_MIN_HEIGHT,
                    borderRadius: 2,
                    border: "1px dashed",
                    borderColor: "divider",
                    display: "flex",
                    alignItems: "center",
                    justifyContent: "center",
                    bgcolor: "action.hover",
                    px: 2,
                }}
            >
                <Typography variant="body2" color="text.disabled" textAlign="center">
                    Sin fotos para este producto
                </Typography>
            </Box>
        );
    }

    const altBase = productName;
    const [hero, ...others] = productImages;
    const heroSrc = imgUrl(hero.url);

    return (
        <Box sx={{ display: "flex", flexDirection: "column", gap: 1.5, width: "100%" }}>
            <Box
                sx={{
                    position: "relative",
                    width: "100%",
                    minHeight: HERO_MIN_HEIGHT,
                    maxHeight: HERO_MAX_HEIGHT,
                    borderRadius: 2,
                    overflow: "hidden",
                    border: "2px solid",
                    borderColor: hero.isMain ? "primary.main" : "divider",
                    bgcolor: "background.paper",
                    display: "flex",
                    alignItems: "center",
                    justifyContent: "center",
                    p: 1,
                }}
            >
                <Box
                    component="img"
                    src={heroSrc}
                    alt={altBase}
                    sx={{
                        maxWidth: "100%",
                        maxHeight: HERO_MAX_HEIGHT - 20,
                        width: "auto",
                        height: "auto",
                        objectFit: "contain",
                        display: "block",
                    }}
                />
                <Tooltip title="Ampliar">
                    <IconButton
                        size="medium"
                        onClick={() => onExpand(heroSrc, altBase)}
                        aria-label="Ampliar imagen principal"
                        sx={{
                            position: "absolute",
                            bottom: 10,
                            right: 10,
                            bgcolor: "rgba(0,0,0,0.55)",
                            color: "common.white",
                            "&:hover": { bgcolor: "rgba(0,0,0,0.75)" },
                        }}
                    >
                        <ZoomInRoundedIcon />
                    </IconButton>
                </Tooltip>
            </Box>

            {others.length > 0 && (
                <Box>
                    <Typography variant="caption" color="text.secondary" sx={{ display: "block", mb: 1 }}>
                        Más fotos
                    </Typography>
                    <Box sx={{ display: "flex", flexWrap: "wrap", gap: 1 }}>
                        {others.map((img) => {
                            const src = imgUrl(img.url);
                            return (
                                <ProductImageThumb
                                    key={img.id}
                                    src={src}
                                    alt={altBase}
                                    size={secondaryThumbSize}
                                    isMain={img.isMain}
                                    emphasized={img.isMain}
                                    onExpand={() => onExpand(src, altBase)}
                                />
                            );
                        })}
                    </Box>
                </Box>
            )}
        </Box>
    );
}
