'use client';

import { useCallback, useEffect, useMemo, useState } from "react";
import { useRouter } from "next/navigation";
import {
    Alert,
    Box,
    Button,
    Card,
    CardContent,
    Chip,
    CircularProgress,
    Divider,
    Grid,
    IconButton,
    Paper,
    Skeleton,
    Typography,
    Tooltip,
    Stack,
    Snackbar,
} from "@mui/material";
import ArrowBackRoundedIcon from "@mui/icons-material/ArrowBackRounded";
import InventoryRoundedIcon from "@mui/icons-material/Inventory2Rounded";
import WidgetsRoundedIcon from "@mui/icons-material/WidgetsRounded";
import StarRoundedIcon from "@mui/icons-material/StarRounded";
import CheckCircleRoundedIcon from "@mui/icons-material/CheckCircleRounded";
import CancelRoundedIcon from "@mui/icons-material/CancelRounded";
import EditRoundedIcon from "@mui/icons-material/EditRounded";
import useMediaQuery from "@mui/material/useMediaQuery";
import { useTheme, alpha } from "@mui/material/styles";

import { CategoryService } from "../services/categories.service";
import { useGetCategoryById } from "../hooks/categoriesHooks";
import { Product } from "@/features/products/types/productsTypes";
import { formatDateTime as fmtDateTime } from "@/shared/utils/dateFormat";
import { toMediaUrl } from "@/shared/utils/mediaUrl";
import { ImageLightbox, ProductImageThumb } from "@/features/products/components/productImageUi";
import EditProduct from "@/features/products/components/EditProduct";
import { useHasPermission } from "@/shared/hooks/usePermission";
import { PERMISSIONS }      from "@/shared/config/permissions";

interface Props {
    id: number;
}

const currency = (value: number) =>
    new Intl.NumberFormat("es-PE", { style: "currency", currency: "PEN", maximumFractionDigits: 2 }).format(value);

export default function CategoryDetails({ id }: Props) {
    const router = useRouter();
    const theme = useTheme();
    const isSmallScreen = useMediaQuery(theme.breakpoints.down("sm"));

    const { data: category, loading: categoryLoading, error: categoryError, refetch: refetchCategory } = useGetCategoryById(id, !!id);
    const [products, setProducts] = useState<Product[]>([]);
    const [productsLoading, setProductsLoading] = useState(false);
    const [productsError, setProductsError] = useState<string | null>(null);
    const [imageLightbox, setImageLightbox] = useState<{ src: string; alt: string } | null>(null);

    const [editProductOpen, setEditProductOpen] = useState(false);
    const [selectedProduct, setSelectedProduct] = useState<Product | null>(null);
    const [snackbar, setSnackbar] = useState<{ open: boolean; message: string; severity: "success" | "error" }>({
        open: false,
        message: "",
        severity: "success"
    });

    const canUpdate = useHasPermission(PERMISSIONS.PRODUCTS.UPDATE);

    const fetchProducts = useCallback(() => {
        if (!id) return;
        setProductsLoading(true);
        setProductsError(null);
        CategoryService.getCategoryProducts(id)
            .then(setProducts)
            .catch((err) => {
                console.error("[CategoryDetails - fetchProducts]", err);
                setProductsError("No se pudieron cargar los productos de la categoría.");
            })
            .finally(() => setProductsLoading(false));
    }, [id]);

    useEffect(() => {
        fetchProducts();
    }, [fetchProducts]);

    const activeProducts = useMemo(
        () => products.filter((p) => p.isActive),
        [products]
    );

    const handleBack = () => {
        router.push("/categories");
    };

    const handleEditProduct = (product: Product) => {
        (document.activeElement as HTMLElement)?.blur();
        setSelectedProduct(product);
        setEditProductOpen(true);
    };

    if (categoryLoading) {
        return (
            <Box sx={{ p: 4, display: "flex", flexDirection: "column", gap: 3 }}>
                <Skeleton variant="rectangular" width={180} height={40} sx={{ borderRadius: 1 }} />
                <Skeleton variant="rounded" height={160} sx={{ borderRadius: 2 }} />
                <Skeleton variant="text" width="40%" height={32} />
                <Grid container spacing={2}>
                    <Grid size={{ xs: 12, md: 6 }}>
                        <Skeleton variant="rounded" height={220} sx={{ borderRadius: 2 }} />
                    </Grid>
                    <Grid size={{ xs: 12, md: 6 }}>
                        <Skeleton variant="rounded" height={220} sx={{ borderRadius: 2 }} />
                    </Grid>
                </Grid>
            </Box>
        );
    }

    if (categoryError || !category) {
        return (
            <Box sx={{ p: 3 }}>
                <Button
                    startIcon={<ArrowBackRoundedIcon />}
                    onClick={handleBack}
                    sx={{ mb: 3 }}
                >
                    Volver a categorías
                </Button>
                <Alert severity="error">
                    {categoryError || "No se encontró la categoría seleccionada."}
                </Alert>
            </Box>
        );
    }

    return (
        <Box sx={{ display: "flex", flexDirection: "column", gap: 4, pb: 6 }}>
            {/* Header Navigation */}
            <Box sx={{ display: "flex", alignItems: "center", gap: 2 }}>
                <IconButton onClick={handleBack} aria-label="Volver">
                    <ArrowBackRoundedIcon />
                </IconButton>
                <Box>
                    <Typography variant="h5" fontWeight={800} sx={{ lineHeight: 1.2 }}>
                        Detalle de Categoría: {category.name}
                    </Typography>
                    <Typography variant="body2" color="text.secondary">
                        Monitoreo general de los productos asociados
                    </Typography>
                </Box>
            </Box>

            {/* General Metrics & Info Grid */}
            <Grid container spacing={3}>
                {/* General Info Card */}
                <Grid size={{ xs: 12, md: 7 }}>
                    <Paper
                        variant="outlined"
                        sx={{
                            p: 3,
                            height: "100%",
                            borderRadius: 3,
                            display: "flex",
                            flexDirection: "column",
                            gap: 2,
                            borderColor: (t) => alpha(t.palette.divider, 0.2),
                            bgcolor: (t) =>
                                t.palette.mode === "dark"
                                    ? alpha(t.palette.background.paper, 0.55)
                                    : t.palette.background.paper,
                        }}
                    >
                        <Typography variant="subtitle1" fontWeight={700} color="primary" gutterBottom>
                            Información de la Categoría
                        </Typography>
                        
                        <Grid container spacing={2}>
                            <Grid size={{ xs: 12, sm: 6 }}>
                                <Typography variant="caption" color="text.secondary" display="block">
                                    Nombre de la Categoría
                                </Typography>
                                <Typography variant="body1" fontWeight={600} gutterBottom>
                                    {category.name}
                                </Typography>
                            </Grid>
                            <Grid size={{ xs: 12, sm: 6 }}>
                                <Typography variant="caption" color="text.secondary" display="block">
                                    Estado
                                </Typography>
                                <Chip
                                    label={category.isActive ? "Activo" : "Inactivo"}
                                    size="small"
                                    color={category.isActive ? "success" : "error"}
                                    variant="outlined"
                                    icon={category.isActive ? <CheckCircleRoundedIcon /> : <CancelRoundedIcon />}
                                    sx={{ mt: 0.5, fontWeight: 600 }}
                                />
                            </Grid>
                            <Grid size={12}>
                                <Typography variant="caption" color="text.secondary" display="block">
                                    Descripción
                                </Typography>
                                <Typography variant="body2" color="text.primary" sx={{ whiteSpace: "pre-wrap" }}>
                                    {category.description || "Sin descripción proporcionada."}
                                </Typography>
                            </Grid>
                            <Grid size={{ xs: 12, sm: 6 }}>
                                <Typography variant="caption" color="text.secondary" display="block">
                                    Fecha de Creación
                                </Typography>
                                <Typography variant="body2" color="text.secondary">
                                    {fmtDateTime(category.createdAt)}
                                </Typography>
                            </Grid>
                            <Grid size={{ xs: 12, sm: 6 }}>
                                <Typography variant="caption" color="text.secondary" display="block">
                                    Última Actualización
                                </Typography>
                                <Typography variant="body2" color="text.secondary">
                                    {fmtDateTime(category.updatedAt)}
                                </Typography>
                            </Grid>
                        </Grid>
                    </Paper>
                </Grid>

                {/* Metrics Grid */}
                <Grid size={{ xs: 12, md: 5 }}>
                    <Grid container spacing={2} sx={{ height: "100%" }}>
                        {/* Metric 1: Products */}
                        <Grid size={{ xs: 6, sm: 6, md: 12 }}>
                            <Card
                                variant="outlined"
                                sx={{
                                    borderRadius: 3,
                                    borderColor: (t) => alpha(t.palette.divider, 0.2),
                                }}
                            >
                                <CardContent sx={{ display: "flex", alignItems: "center", gap: 2, "&:last-child": { pb: 2 } }}>
                                    <Box
                                        sx={{
                                            p: 1.5,
                                            borderRadius: 2.5,
                                            bgcolor: (t) => alpha(t.palette.primary.main, 0.1),
                                            color: "primary.main",
                                            display: "flex",
                                        }}
                                    >
                                        <WidgetsRoundedIcon />
                                    </Box>
                                    <Box>
                                        <Typography variant="h5" fontWeight={800} color="text.primary">
                                            {category.productCount ?? 0}
                                        </Typography>
                                        <Typography variant="caption" color="text.secondary" fontWeight={500}>
                                            Productos Totales
                                        </Typography>
                                    </Box>
                                </CardContent>
                            </Card>
                        </Grid>

                        {/* Metric 2: Total Stock */}
                        <Grid size={{ xs: 6, sm: 6, md: 12 }}>
                            <Card
                                variant="outlined"
                                sx={{
                                    borderRadius: 3,
                                    borderColor: (t) => alpha(t.palette.divider, 0.2),
                                }}
                            >
                                <CardContent sx={{ display: "flex", alignItems: "center", gap: 2, "&:last-child": { pb: 2 } }}>
                                    <Box
                                        sx={{
                                            p: 1.5,
                                            borderRadius: 2.5,
                                            bgcolor: (t) => alpha(t.palette.success.main, 0.1),
                                            color: "success.main",
                                            display: "flex",
                                        }}
                                    >
                                        <InventoryRoundedIcon />
                                    </Box>
                                    <Box>
                                        <Typography variant="h5" fontWeight={800} color="text.primary">
                                            {category.totalStock ?? 0}
                                        </Typography>
                                        <Typography variant="caption" color="text.secondary" fontWeight={500}>
                                            Unidades en Inventario
                                        </Typography>
                                    </Box>
                                </CardContent>
                            </Card>
                        </Grid>
                    </Grid>
                </Grid>
            </Grid>

            <Divider />

            {/* Products List */}
            <Box>
                <Typography variant="h6" fontWeight={750} sx={{ mb: 3 }}>
                    Productos Activos ({activeProducts.length})
                </Typography>

                {productsLoading ? (
                    <Box sx={{ display: "flex", flexDirection: "column", gap: 2 }}>
                        <Skeleton variant="rounded" height={100} sx={{ borderRadius: 2 }} />
                        <Skeleton variant="rounded" height={100} sx={{ borderRadius: 2 }} />
                        <Skeleton variant="rounded" height={100} sx={{ borderRadius: 2 }} />
                    </Box>
                ) : productsError ? (
                    <Alert severity="error">{productsError}</Alert>
                ) : activeProducts.length === 0 ? (
                    <Paper
                        variant="outlined"
                        sx={{
                            p: 5,
                            textAlign: "center",
                            borderRadius: 3,
                            borderColor: (t) => alpha(t.palette.divider, 0.15),
                            bgcolor: (t) => alpha(t.palette.action.hover, 0.2),
                        }}
                    >
                        <InventoryRoundedIcon sx={{ fontSize: 48, color: "text.disabled", mb: 1.5 }} />
                        <Typography variant="subtitle1" fontWeight={700} color="text.secondary" gutterBottom>
                            Sin productos activos
                        </Typography>
                        <Typography variant="body2" color="text.secondary" sx={{ maxWidth: 400, mx: "auto" }}>
                            Esta categoría no tiene productos registrados actualmente o se encuentran inactivos.
                        </Typography>
                    </Paper>
                ) : (
                    <Box sx={{ display: "flex", flexDirection: "column", gap: 3 }}>
                        {activeProducts.map((product) => {
                                            return (
                                <Paper
                                    key={product.id}
                                    variant="outlined"
                                    sx={{
                                        borderRadius: 3,
                                        overflow: "hidden",
                                        borderColor: (t) => alpha(t.palette.divider, 0.2),
                                        transition: "box-shadow 0.2s, border-color 0.2s",
                                        "&:hover": {
                                            boxShadow: (t) => t.shadows[1],
                                            borderColor: (t) => alpha(t.palette.primary.main, 0.35),
                                        },
                                    }}
                                >
                                    {/* Product Top Header */}
                                    <Box
                                        sx={{
                                            p: { xs: 2, sm: 3 },
                                            bgcolor: (t) =>
                                                t.palette.mode === "dark"
                                                    ? alpha(t.palette.background.paper, 0.4)
                                                    : alpha(t.palette.action.hover, 0.15),
                                            borderBottom: "1px solid",
                                            borderColor: "divider",
                                            display: "flex",
                                            flexDirection: { xs: "column", sm: "row" },
                                            justifyContent: "space-between",
                                            alignItems: { xs: "flex-start", sm: "center" },
                                            gap: 2,
                                        }}
                                    >
                                        <Box>
                                            <Stack direction="row" alignItems="center" spacing={1} flexWrap="wrap" useFlexGap>
                                                <Typography variant="subtitle1" fontWeight={750} sx={{ fontSize: "1.1rem" }}>
                                                    {product.name}
                                                </Typography>
                                                {product.isFeatured && (
                                                    <Tooltip title="Producto Destacado">
                                                        <Chip
                                                            label="Destacado"
                                                            size="small"
                                                            color="warning"
                                                            variant="outlined"
                                                            icon={<StarRoundedIcon sx={{ color: "warning.main" }} />}
                                                            sx={{ height: 20, fontSize: "0.7rem", fontWeight: 700 }}
                                                        />
                                                    </Tooltip>
                                                )}
                                                <Chip
                                                    label={`Min. Stock: ${product.minStock}`}
                                                    size="small"
                                                    variant="outlined"
                                                    sx={{ height: 20, fontSize: "0.7rem", fontWeight: 500 }}
                                                />
                                            </Stack>
                                            <Typography variant="caption" color="text.secondary" display="block" sx={{ mt: 0.5 }}>
                                                ID: #{product.id} • Creado el {fmtDateTime(product.createdAt)}
                                            </Typography>
                                        </Box>

                                        {/* Product Price & General Stock Metrics & Actions */}
                                        <Stack
                                            direction={{ xs: "column", sm: "row" }}
                                            spacing={3.5}
                                            alignItems={{ xs: "stretch", sm: "center" }}
                                            sx={{ alignSelf: { xs: "stretch", sm: "auto" } }}
                                        >
                                            <Stack direction="row" spacing={3} sx={{ justifyContent: { xs: "space-between", sm: "flex-end" } }}>
                                                <Box sx={{ textAlign: { xs: "left", sm: "right" } }}>
                                                    <Typography variant="caption" color="text.secondary" display="block">
                                                        Precio Compra
                                                    </Typography>
                                                    <Typography variant="body2" fontWeight={600} color="text.primary">
                                                        {currency(product.purchasePrice)}
                                                    </Typography>
                                                </Box>
                                                <Box sx={{ textAlign: { xs: "left", sm: "right" } }}>
                                                    <Typography variant="caption" color="text.secondary" display="block">
                                                        Precio Venta
                                                    </Typography>
                                                    <Typography variant="body2" fontWeight={700} color="primary.main">
                                                        {currency(product.salePrice)}
                                                    </Typography>
                                                </Box>
                                                <Box sx={{ textAlign: "right" }}>
                                                    <Typography variant="caption" color="text.secondary" display="block">
                                                        Total Vendidos
                                                    </Typography>
                                                    <Typography variant="body2" fontWeight={600} color="text.primary">
                                                        {product.totalSold ?? 0} uds.
                                                    </Typography>
                                                </Box>
                                            </Stack>

                                            {canUpdate && (
                                                <Button
                                                    variant="contained"
                                                    size="small"
                                                    startIcon={<EditRoundedIcon />}
                                                    onClick={() => handleEditProduct(product)}
                                                    sx={{
                                                        borderRadius: 2.5,
                                                        textTransform: "none",
                                                        fontWeight: 750,
                                                        px: 2,
                                                        py: 0.75,
                                                        boxShadow: "none",
                                                        alignSelf: { xs: "stretch", sm: "center" },
                                                        bgcolor: "primary.main",
                                                        whiteSpace: "nowrap",
                                                        flexShrink: 0,
                                                        minWidth: "fit-content",
                                                        "&:hover": {
                                                            bgcolor: "primary.dark",
                                                            boxShadow: (t) => `0 4px 12px ${alpha(t.palette.primary.main, 0.2)}`,
                                                        }
                                                    }}
                                                >
                                                    Editar
                                                </Button>
                                            )}
                                        </Stack>
                                    </Box>

                                    {/* Product summary */}
                                    <Box sx={{ p: { xs: 2, sm: 3 } }}>
                                        {(() => {
                                            const stock = product.stock ?? 0;
                                            const min = product.minStock ?? 0;
                                            let stockColor: "success" | "warning" | "error" = "success";
                                            let stockTooltip = "Stock adecuado";
                                            if (stock <= 0) {
                                                stockColor = "error";
                                                stockTooltip = "Sin stock (agotado)";
                                            } else if (stock <= min) {
                                                stockColor = "error";
                                                stockTooltip = `Bajo stock (mínimo: ${min})`;
                                            } else if (stock <= min + 5) {
                                                stockColor = "warning";
                                                stockTooltip = "Stock próximo al mínimo";
                                            }
                                            const images = product.images ?? [];
                                            return (
                                                <Stack
                                                    direction={{ xs: "column", md: "row" }}
                                                    spacing={2}
                                                    justifyContent="space-between"
                                                    alignItems={{ xs: "flex-start", md: "center" }}
                                                >
                                                    <Stack direction="row" spacing={1} flexWrap="wrap" useFlexGap alignItems="center">
                                                        <Chip
                                                            label={product.sku ? `SKU: ${product.sku}` : "Sin SKU"}
                                                            size="small"
                                                            variant="outlined"
                                                            sx={{
                                                                height: 24,
                                                                fontSize: "0.75rem",
                                                                fontWeight: 600,
                                                                borderColor: "divider",
                                                                color: product.sku ? "text.secondary" : "text.disabled",
                                                                borderStyle: product.sku ? "solid" : "dashed",
                                                            }}
                                                        />
                                                        <Tooltip title={stockTooltip}>
                                                            <Chip
                                                                label={`Stock: ${stock}`}
                                                                size="small"
                                                                color={stockColor}
                                                                variant="outlined"
                                                                sx={{ fontWeight: 700, fontSize: "0.75rem" }}
                                                            />
                                                        </Tooltip>
                                                        <Chip
                                                            label={`Mín. stock: ${min}`}
                                                            size="small"
                                                            variant="outlined"
                                                            sx={{ height: 24, fontSize: "0.75rem", fontWeight: 700, borderColor: "divider", color: "text.secondary" }}
                                                        />
                                                    </Stack>

                                                    <Stack direction="row" spacing={3} alignItems="center" flexWrap="wrap" useFlexGap>
                                                        <Box>
                                                            <Typography variant="caption" color="text.secondary" display="block">
                                                                Costo Compra
                                                            </Typography>
                                                            <Typography variant="body2" fontWeight={500} color="text.secondary">
                                                                {currency(product.purchasePrice)}
                                                            </Typography>
                                                        </Box>
                                                        <Box>
                                                            <Typography variant="caption" color="text.secondary" display="block">
                                                                Precio Venta
                                                            </Typography>
                                                            <Typography variant="body2" fontWeight={700} color="primary.main">
                                                                {currency(product.salePrice)}
                                                            </Typography>
                                                        </Box>
                                                        <Box sx={{ display: "flex", gap: 0.75, flexWrap: "wrap" }}>
                                                            {images.length === 0 ? (
                                                                <Typography variant="caption" color="text.disabled" sx={{ fontStyle: "italic" }}>
                                                                    Sin fotos
                                                                </Typography>
                                                            ) : (
                                                                images.slice(0, 3).map((img) => {
                                                                    const src = toMediaUrl(img.url);
                                                                    const alt = `${product.name} — imagen`;
                                                                    return (
                                                                        <ProductImageThumb
                                                                            key={img.id}
                                                                            src={src}
                                                                            alt={alt}
                                                                            size={40}
                                                                            isMain={img.isMain}
                                                                            emphasized={img.isMain}
                                                                            onExpand={() => setImageLightbox({ src, alt })}
                                                                        />
                                                                    );
                                                                })
                                                            )}
                                                        </Box>
                                                    </Stack>
                                                </Stack>
                                            );
                                        })()}
                                    </Box>
                                </Paper>
                            );
                        })}
                    </Box>
                )}
            </Box>

            {/* Lightbox Modal for image enlargement */}
            <ImageLightbox
                open={imageLightbox !== null}
                src={imageLightbox?.src ?? ""}
                alt={imageLightbox?.alt ?? ""}
                onClose={() => setImageLightbox(null)}
            />

            {/* Edit Product Modal */}
            <EditProduct
                open={editProductOpen}
                product={selectedProduct}
                onClose={() => setEditProductOpen(false)}
                onSuccess={() => {
                    fetchProducts();
                    refetchCategory();
                    setSnackbar({
                        open: true,
                        message: "Producto actualizado exitosamente.",
                        severity: "success"
                    });
                }}
            />

            {/* Success Snackbar */}
            <Snackbar
                open={snackbar.open}
                autoHideDuration={4000}
                onClose={() => setSnackbar((prev) => ({ ...prev, open: false }))}
                anchorOrigin={{ vertical: "top", horizontal: "center" }}
            >
                <Alert
                    severity={snackbar.severity}
                    variant="filled"
                    onClose={() => setSnackbar((prev) => ({ ...prev, open: false }))}
                >
                    {snackbar.message}
                </Alert>
            </Snackbar>
        </Box>
    );
}
