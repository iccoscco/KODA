'use client';

import { useState, useEffect, useRef } from "react";
import {
    Alert,
    Autocomplete,
    Box,
    Button,
    Chip,
    CircularProgress,
    Dialog,
    DialogActions,
    DialogContent,
    DialogTitle,
    Divider,
    FormControl,
    FormHelperText,
    IconButton,
    InputAdornment,
    Stack,
    TextField,
    Typography,
} from "@mui/material";
import CloseRoundedIcon from "@mui/icons-material/CloseRounded";
import SaveRoundedIcon from "@mui/icons-material/SaveRounded";
import {
    useUpdateProduct,
    useAllCategoriesSelect,
    useUploadProductImages,
    useDeleteProductImage,
    useSetMainProductImage,
} from "../hooks/productsHooks";
import { ProductService } from "../services/products.service";
import { Product } from "../types/productsTypes";
import { toMediaUrl } from "@/shared/utils/mediaUrl";
import {
    ImageLightbox,
    ProductAddMoreImagesButton,
    ProductImageThumb,
    ProductPrimaryImageDropSlot,
    PRODUCT_PRIMARY_IMAGE_SIZE,
} from "./productImageUi";
import { NumericField } from "@/shared/components/NumericField";

const imgUrl = (path: string) => toMediaUrl(path);

interface Props {
    open: boolean;
    product: Product | null;
    onClose: () => void;
    onSuccess: () => void;
}

type FormErrors = Record<string, string>;

function SectionTitle({ children, sx }: { children: React.ReactNode; sx?: object }) {
    return (
        <Typography
            variant="overline"
            sx={{
                color: "primary.main",
                fontWeight: 700,
                letterSpacing: "0.14em",
                display: "block",
                mb: 1.25,
                lineHeight: 1.4,
                ...sx,
            }}
        >
            {children}
        </Typography>
    );
}

interface PendingUpload {
    files: File[];
    previews: { url: string; name: string }[];
}

export default function EditProduct({ open, product, onClose, onSuccess }: Props) {
    // ── Hooks ──────────────────────────────────────────────────────────────────
    const { execute: updateProduct } = useUpdateProduct();
    const { execute: uploadImages } = useUploadProductImages();
    const { execute: deleteImage } = useDeleteProductImage();
    const { execute: setMainImage, loading: settingMainImage } = useSetMainProductImage();
    const { data: categories, loading: catsLoading } = useAllCategoriesSelect(open);

    // ── Estado del producto ────────────────────────────────────────────────────
    const [productDetail, setProductDetail] = useState<Product | null>(null);
    const [loadingDetail, setLoadingDetail] = useState(false);

    const [name, setName] = useState("");
    const [purchasePrice, setPurchasePrice] = useState("");
    const [salePrice, setSalePrice] = useState("");
    const [stock, setStock] = useState("0");
    const [minStock, setMinStock] = useState("");
    const [sku, setSku] = useState("");
    const [categoryId, setCategoryId] = useState<number | "">("");
    const [errors, setErrors] = useState<FormErrors>({});

    // ── Imágenes ───────────────────────────────────────────────────────────────
    /** Imágenes del servidor marcadas para eliminar al guardar. */
    const [pendingDeleteImageIds, setPendingDeleteImageIds] = useState<number[]>([]);
    /** Archivos nuevos (se suben al guardar). */
    const [pendingUpload, setPendingUpload] = useState<PendingUpload>({ files: [], previews: [] });
    const imagePickerRef = useRef<HTMLInputElement>(null);

    // ── Envío ──────────────────────────────────────────────────────────────────
    const [submitting, setSubmitting] = useState(false);
    const [submitError, setSubmitError] = useState<string | null>(null);
    const [imageLightbox, setImageLightbox] = useState<{ src: string; alt: string } | null>(null);

    const revokePreviews = (previews: { url: string }[]) =>
        previews.forEach((p) => { if (p.url.startsWith("blob:")) URL.revokeObjectURL(p.url); });

    // ── Carga del producto ─────────────────────────────────────────────────────
    const loadProduct = async (id: number) => {
        setLoadingDetail(true);
        try {
            const fresh = await ProductService.getProduct(id);
            setProductDetail(fresh);
            setName(fresh.name);
            setPurchasePrice(String(fresh.purchasePrice));
            setSalePrice(String(fresh.salePrice));
            setStock(String(fresh.stock ?? 0));
            setMinStock(String(fresh.minStock));
            setSku(fresh.sku ?? "");
            setCategoryId(fresh.categoryId);
        } catch (err) {
            console.error("[EditProduct] load", err);
        } finally {
            setLoadingDetail(false);
        }
    };

    useEffect(() => {
        if (!open || !product?.id) return;
        setErrors({});
        setSubmitError(null);
        setPendingDeleteImageIds([]);
        setPendingUpload((prev) => {
            revokePreviews(prev.previews);
            return { files: [], previews: [] };
        });
        loadProduct(product.id);
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [open, product?.id]);

    const handleClose = () => {
        (document.activeElement as HTMLElement)?.blur();
        queueMicrotask(() => {
            onClose();
        });
    };

    // ── Gestión de imágenes ────────────────────────────────────────────────────
    const markForDeletion = (imageId: number) =>
        setPendingDeleteImageIds((prev) => [...prev, imageId]);

    const appendPendingImages = (files: File[]) => {
        const valid = files.filter((f) => f.type.startsWith("image/"));
        if (!valid.length) return;
        setPendingUpload((prev) => ({
            files: [...prev.files, ...valid],
            previews: [...prev.previews, ...valid.map((f) => ({ url: URL.createObjectURL(f), name: f.name }))],
        }));
    };

    const handleImageFileChange = (e: React.ChangeEvent<HTMLInputElement>) => {
        const files = Array.from(e.target.files ?? []);
        e.target.value = "";
        appendPendingImages(files);
    };

    const removePendingImageAt = (index: number) => {
        setPendingUpload((prev) => {
            revokePreviews([prev.previews[index]].filter(Boolean));
            return {
                files: prev.files.filter((_, i) => i !== index),
                previews: prev.previews.filter((_, i) => i !== index),
            };
        });
    };

    const makePendingImageMain = (index: number) => {
        if (index === 0) return;
        setPendingUpload((prev) => {
            const files = [...prev.files];
            const previews = [...prev.previews];
            [files[0], files[index]] = [files[index], files[0]];
            [previews[0], previews[index]] = [previews[index], previews[0]];
            return { files, previews };
        });
    };

    const handleServerImageSetMain = async (imageId: number) => {
        const ok = await setMainImage(imageId);
        if (!ok) return;
        setProductDetail((prev) => {
            if (!prev) return prev;
            const nextImages = prev.images
                .map((im) => ({ ...im, isMain: im.id === imageId }))
                .sort((a, b) => {
                    if (a.isMain !== b.isMain) return a.isMain ? -1 : 1;
                    return a.id - b.id;
                });
            return { ...prev, images: nextImages };
        });
    };

    // ── Validación ─────────────────────────────────────────────────────────────
    const validate = (): boolean => {
        const errs: FormErrors = {};
        if (!name.trim()) errs.name = "Requerido";
        if (!purchasePrice || Number(purchasePrice) <= 0) errs.purchasePrice = "Ingresa un precio válido";
        if (!salePrice || Number(salePrice) <= 0) errs.salePrice = "Ingresa un precio válido";
        if (stock.trim() === "" || Number(stock) < 0) errs.stock = "Ingresa un stock válido";
        if (!minStock || Number(minStock) < 0) errs.minStock = "Requerido";
        if (!categoryId) errs.categoryId = "Requerido";
        setErrors(errs);
        return Object.keys(errs).length === 0;
    };

    // ── Guardar ────────────────────────────────────────────────────────────────
    const handleSubmit = async () => {
        if (!product || !productDetail || !validate()) return;
        setSubmitting(true);
        setSubmitError(null);
        try {
            // 1 ─ Datos del producto (incluye stock y SKU)
            const updated = await updateProduct(product.id, {
                name: name.trim(),
                purchasePrice: parseFloat(purchasePrice),
                salePrice: parseFloat(salePrice),
                isFeatured: productDetail.isFeatured,
                categoryId: categoryId as number,
                minStock: parseInt(minStock, 10),
                stock: parseInt(stock, 10),
                sku: sku.trim(),
            });
            if (!updated) throw new Error("No se pudo actualizar el producto");

            // 2 ─ Eliminar imágenes marcadas
            for (const imgId of pendingDeleteImageIds) {
                await deleteImage(imgId);
            }

            // 3 ─ Subir imágenes nuevas
            if (pendingUpload.files.length > 0) {
                const ok = await uploadImages(product.id, pendingUpload.files);
                if (!ok) throw new Error("No se pudieron subir las imágenes");
            }

            onSuccess();
            handleClose();
        } catch (err) {
            console.error("[EditProduct] submit", err);
            setSubmitError("Ocurrió un error al guardar. Verifica los datos e intenta de nuevo.");
        } finally {
            setSubmitting(false);
        }
    };

    const isBusy = submitting || loadingDetail;
    const imageThumbMainBusy = isBusy || settingMainImage;

    // ── Derivados de imágenes ──────────────────────────────────────────────────
    const serverImages = productDetail?.images ?? [];
    const visible = serverImages.filter((img) => !pendingDeleteImageIds.includes(img.id));
    const toDelete = serverImages.length - visible.length;
    const pendingPrev = pendingUpload.previews;
    const serverHero = visible[0];
    const serverTail = visible.slice(1);
    const hasAnyImage = visible.length > 0 || pendingPrev.length > 0;
    const pendingThumbs = serverHero
        ? pendingPrev.map((p, idx) => ({ p, idx }))
        : pendingPrev.slice(1).map((p, idx) => ({ p, idx: idx + 1 }));

    const openFilePicker = () => imagePickerRef.current?.click();

    // ─────────────────────────────────────────────────────────────────────────
    return (
        <>
            <Dialog
                open={open}
                onClose={handleClose}
                maxWidth="md"
                fullWidth
                closeAfterTransition={false}
                disableRestoreFocus
                slotProps={{
                    paper: {
                        sx: {
                            m: { xs: 2, sm: 3 },
                            maxHeight: { xs: "calc(100vh - 32px)", sm: "calc(100vh - 48px)" },
                            display: "flex",
                            flexDirection: "column",
                            borderRadius: 2,
                        },
                    },
                }}
            >
                <DialogTitle
                    sx={{
                        display: "flex",
                        justifyContent: "space-between",
                        alignItems: "center",
                        pr: 1,
                        py: 2,
                        px: { xs: 1.5, sm: 3 },
                        borderBottom: 1,
                        borderColor: "divider",
                        flexShrink: 0,
                    }}
                >
                    <Typography
                        component="span"
                        variant="h6"
                        fontWeight={800}
                        letterSpacing="0.06em"
                        sx={{ color: "primary.main", fontSize: { xs: "1rem", sm: "1.25rem" }, pr: 1 }}
                    >
                        Editar producto
                    </Typography>
                    <IconButton size="small" onClick={handleClose} disabled={isBusy} aria-label="Cerrar">
                        <CloseRoundedIcon fontSize="small" />
                    </IconButton>
                </DialogTitle>

                <DialogContent
                    dividers
                    sx={{
                        display: "flex",
                        flexDirection: "column",
                        gap: 0,
                        pt: 2.5,
                        px: { xs: 1.5, sm: 3 },
                        overflowX: "hidden",
                        flex: 1,
                        minHeight: 0,
                    }}
                >
                    {loadingDetail && !productDetail ? (
                        <Box sx={{ display: "flex", justifyContent: "center", py: 6 }}>
                            <CircularProgress />
                        </Box>
                    ) : (
                        <>
                            {submitError && <Alert severity="error" sx={{ mb: 2.5 }}>{submitError}</Alert>}

                            <Box
                                sx={{
                                    display: "grid",
                                    gridTemplateColumns: { xs: "1fr", md: "1fr 1fr" },
                                    gap: { xs: 2.5, md: 4 },
                                    alignItems: "start",
                                    mb: 1,
                                }}
                            >
                                <Stack spacing={2}>
                                    <Box>
                                        <SectionTitle>Información básica</SectionTitle>
                                        <Stack spacing={2}>
                                            <TextField
                                                label="Nombre del producto"
                                                value={name}
                                                onChange={(e) => setName(e.target.value)}
                                                fullWidth
                                                size="small"
                                                required
                                                error={!!errors.name}
                                                helperText={errors.name}
                                            />
                                            <TextField
                                                label="SKU (opcional)"
                                                value={sku}
                                                onChange={(e) => setSku(e.target.value)}
                                                fullWidth
                                                size="small"
                                            />
                                            <FormControl fullWidth size="small" required error={!!errors.categoryId}>
                                                <Autocomplete
                                                    options={categories}
                                                    value={categories.find((c) => c.id === categoryId) ?? null}
                                                    getOptionLabel={(option) => option.name}
                                                    getOptionKey={(option) => option.id}
                                                    isOptionEqualToValue={(opt, val) => opt.id === val.id}
                                                    renderInput={(params) => (
                                                        <TextField {...params} label="Categoría" placeholder="Buscar…" />
                                                    )}
                                                    onChange={(_, value) => setCategoryId(value?.id ?? "")}
                                                    loading={catsLoading}
                                                />
                                                {errors.categoryId && <FormHelperText>{errors.categoryId}</FormHelperText>}
                                            </FormControl>
                                        </Stack>
                                    </Box>
                                </Stack>

                                <Stack spacing={2}>
                                    <Box>
                                        <SectionTitle>Precios</SectionTitle>
                                        <Stack spacing={2}>
                                            <NumericField
                                                label="Precio de compra"
                                                value={purchasePrice}
                                                onChange={(e) => setPurchasePrice(e.target.value)}
                                                fullWidth
                                                size="small"
                                                required
                                                allowDecimals={true}
                                                slotProps={{
                                                    input: {
                                                        startAdornment: <InputAdornment position="start">S/</InputAdornment>,
                                                    },
                                                    htmlInput: { min: 0.01, step: 0.01 },
                                                }}
                                                error={!!errors.purchasePrice}
                                                helperText={errors.purchasePrice}
                                            />
                                            <NumericField
                                                label="Precio de venta"
                                                value={salePrice}
                                                onChange={(e) => setSalePrice(e.target.value)}
                                                fullWidth
                                                size="small"
                                                required
                                                allowDecimals={true}
                                                slotProps={{
                                                    input: {
                                                        startAdornment: <InputAdornment position="start">S/</InputAdornment>,
                                                    },
                                                    htmlInput: { min: 0.01, step: 0.01 },
                                                }}
                                                error={!!errors.salePrice}
                                                helperText={errors.salePrice}
                                            />
                                        </Stack>
                                    </Box>
                                    <Box>
                                        <SectionTitle>Inventario</SectionTitle>
                                        <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                                            <NumericField
                                                label="Stock"
                                                value={stock}
                                                onChange={(e) => setStock(e.target.value)}
                                                fullWidth
                                                size="small"
                                                required
                                                allowDecimals={false}
                                                error={!!errors.stock}
                                                helperText={errors.stock}
                                                slotProps={{ htmlInput: { min: 0 } }}
                                            />
                                            <NumericField
                                                label="Stock mínimo"
                                                value={minStock}
                                                onChange={(e) => setMinStock(e.target.value)}
                                                fullWidth
                                                size="small"
                                                required
                                                allowDecimals={false}
                                                error={!!errors.minStock}
                                                helperText={errors.minStock ?? "Alerta cuando el stock baje de este umbral."}
                                                slotProps={{ htmlInput: { min: 0 } }}
                                            />
                                        </Stack>
                                    </Box>
                                </Stack>
                            </Box>

                            <Divider sx={{ my: 3 }} />

                            <Box>
                                <SectionTitle sx={{ mb: 0.5 }}>Imágenes</SectionTitle>
                                <Box sx={{ display: "flex", alignItems: "center", gap: 1, mb: 1.5, flexWrap: "wrap" }}>
                                    <Chip label={`${visible.length} en servidor`} size="small" variant="outlined" />
                                    {pendingPrev.length > 0 && (
                                        <Chip label={`+${pendingPrev.length} por subir`} size="small" color="primary" variant="outlined" />
                                    )}
                                    {toDelete > 0 && (
                                        <Chip label={`${toDelete} se eliminará al guardar`} size="small" color="error" variant="outlined" />
                                    )}
                                </Box>
                                <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
                                    La imagen principal lleva estrella. Para cambiarla, haz clic en la estrella vacía de otra foto.
                                    Las fotos nuevas se suben al guardar.
                                </Typography>

                                <input
                                    ref={imagePickerRef}
                                    type="file"
                                    accept="image/*"
                                    multiple
                                    hidden
                                    onChange={handleImageFileChange}
                                />

                                <Box sx={{ display: "flex", flexWrap: "wrap", gap: 2.5, alignItems: "flex-start" }}>
                                    {!hasAnyImage ? (
                                        <ProductPrimaryImageDropSlot
                                            onOpenPicker={openFilePicker}
                                            onDropFiles={appendPendingImages}
                                            disabled={isBusy}
                                        />
                                    ) : serverHero ? (
                                        <ProductImageThumb
                                            size={PRODUCT_PRIMARY_IMAGE_SIZE}
                                            src={imgUrl(serverHero.url)}
                                            alt=""
                                            onExpand={() => setImageLightbox({ src: imgUrl(serverHero.url), alt: "Imagen del producto" })}
                                            onRemove={() => markForDeletion(serverHero.id)}
                                            removeTooltip="Marcar para eliminar al guardar"
                                            isMain={serverHero.isMain}
                                            onSetAsMain={
                                                serverHero.isMain
                                                    ? undefined
                                                    : () => { void handleServerImageSetMain(serverHero.id); }
                                            }
                                            setAsMainDisabled={imageThumbMainBusy}
                                        />
                                    ) : pendingPrev[0] ? (
                                        <ProductImageThumb
                                            size={PRODUCT_PRIMARY_IMAGE_SIZE}
                                            src={pendingPrev[0].url}
                                            alt={pendingPrev[0].name}
                                            emphasized
                                            isMain
                                            onExpand={() => setImageLightbox({ src: pendingPrev[0].url, alt: pendingPrev[0].name })}
                                            onRemove={() => removePendingImageAt(0)}
                                        />
                                    ) : null}

                                    {serverTail.map((img) => (
                                        <ProductImageThumb
                                            key={img.id}
                                            src={imgUrl(img.url)}
                                            alt=""
                                            onExpand={() => setImageLightbox({ src: imgUrl(img.url), alt: "Imagen del producto" })}
                                            onRemove={() => markForDeletion(img.id)}
                                            removeTooltip="Marcar para eliminar al guardar"
                                            isMain={img.isMain}
                                            onSetAsMain={
                                                img.isMain
                                                    ? undefined
                                                    : () => { void handleServerImageSetMain(img.id); }
                                            }
                                            setAsMainDisabled={imageThumbMainBusy}
                                        />
                                    ))}

                                    {pendingThumbs.map(({ p, idx }) => (
                                        <ProductImageThumb
                                            key={`pend-${p.name}-${idx}`}
                                            src={p.url}
                                            alt={p.name}
                                            emphasized
                                            onExpand={() => setImageLightbox({ src: p.url, alt: p.name })}
                                            onRemove={() => removePendingImageAt(idx)}
                                            onSetAsMain={idx > 0 ? () => makePendingImageMain(idx) : undefined}
                                            setAsMainDisabled={imageThumbMainBusy}
                                        />
                                    ))}

                                    {hasAnyImage ? (
                                        <ProductAddMoreImagesButton onOpenPicker={openFilePicker} disabled={isBusy} />
                                    ) : null}
                                </Box>
                            </Box>
                        </>
                    )}
                </DialogContent>

                <DialogActions
                    sx={{
                        px: { xs: 1.5, sm: 3 },
                        py: 2,
                        borderTop: 1,
                        borderColor: "divider",
                        gap: 1,
                        flexShrink: 0,
                        flexDirection: { xs: "column", sm: "row" },
                        justifyContent: { xs: "stretch", sm: "flex-end" },
                        "& .MuiButton-root": { width: { xs: "100%", sm: "auto" } },
                    }}
                >
                    <Button variant="outlined" onClick={handleClose} disabled={isBusy}>
                        Cancelar
                    </Button>
                    <Button
                        onClick={handleSubmit}
                        variant="contained"
                        disabled={isBusy || !productDetail}
                        startIcon={submitting ? <CircularProgress size={16} color="inherit" /> : <SaveRoundedIcon />}
                    >
                        {submitting ? "Guardando..." : "Guardar cambios"}
                    </Button>
                </DialogActions>
            </Dialog>

            <ImageLightbox
                open={imageLightbox !== null}
                src={imageLightbox?.src ?? ""}
                alt={imageLightbox?.alt ?? ""}
                onClose={() => setImageLightbox(null)}
            />
        </>
    );
}
