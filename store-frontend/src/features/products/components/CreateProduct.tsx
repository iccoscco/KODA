'use client';

import { useState, useEffect } from "react";
import axios from "axios";
import {
    Alert,
    Autocomplete,
    Box,
    Button,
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
import { useAllCategoriesSelect, useUploadProductImages } from "../hooks/productsHooks";
import { ProductService } from "../services/products.service";
import {
    ImageLightbox,
    ProductAddMoreImagesButton,
    ProductImageThumb,
    ProductPrimaryImageDropSlot,
    PRODUCT_PRIMARY_IMAGE_SIZE,
} from "./productImageUi";
import { NumericField } from "@/shared/components/NumericField";

interface Props {
    open: boolean;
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

const IMAGE_INPUT_ID = "create-product-images";

export default function CreateProduct({ open, onClose, onSuccess }: Props) {

    const [name, setName] = useState("");
    const [purchasePrice, setPurchasePrice] = useState("");
    const [salePrice, setSalePrice] = useState("");
    const [stock, setStock] = useState("0");
    const [minStock, setMinStock] = useState("");
    const [sku, setSku] = useState("");
    const [categoryId, setCategoryId] = useState<number | "">("");
    const [imageFiles, setImageFiles] = useState<File[]>([]);
    const [imagePreviews, setImagePreviews] = useState<{ url: string; name: string }[]>([]);

    const [errors, setErrors] = useState<FormErrors>({});
    const [submitting, setSubmitting] = useState(false);
    const [submitError, setSubmitError] = useState<string | null>(null);
    const [imageLightbox, setImageLightbox] = useState<{ src: string; alt: string } | null>(null);

    const { data: categories, loading: catsLoading } = useAllCategoriesSelect(open);
    const { execute: uploadImages } = useUploadProductImages();

    useEffect(() => {
        if (!open) return;
        setName(""); setPurchasePrice(""); setSalePrice("");
        setStock("0"); setMinStock(""); setSku("");
        setCategoryId("");
        setImageFiles([]); setImagePreviews([]);
        setErrors({}); setSubmitError(null);
    }, [open]);

    // Liberar las URLs de vista previa al cerrar o reemplazarlas
    useEffect(() => {
        return () => {
            imagePreviews.forEach((p) => URL.revokeObjectURL(p.url));
        };
    }, [imagePreviews]);

    const handleClose = () => {
        (document.activeElement as HTMLElement)?.blur();
        queueMicrotask(() => {
            onClose();
        });
    };

    const addImages = (files: File[]) => {
        const valid = files.filter((f) => f.type.startsWith("image/"));
        if (!valid.length) return;
        setImageFiles((prev) => [...prev, ...valid]);
        setImagePreviews((prev) => [
            ...prev,
            ...valid.map((f) => ({ url: URL.createObjectURL(f), name: f.name })),
        ]);
    };

    const handleImageChange = (e: React.ChangeEvent<HTMLInputElement>) => {
        addImages(Array.from(e.target.files ?? []));
        e.target.value = "";
    };

    const removeImageAt = (index: number) => {
        setImageFiles((prev) => prev.filter((_, i) => i !== index));
        setImagePreviews((prev) => prev.filter((_, i) => i !== index));
    };

    const makeImageMain = (index: number) => {
        if (index === 0) return;
        setImageFiles((prev) => {
            const copy = [...prev];
            [copy[0], copy[index]] = [copy[index], copy[0]];
            return copy;
        });
        setImagePreviews((prev) => {
            const copy = [...prev];
            [copy[0], copy[index]] = [copy[index], copy[0]];
            return copy;
        });
    };

    const validate = (): boolean => {
        const errs: FormErrors = {};
        if (!name.trim()) errs.name = "Requerido";
        if (!purchasePrice || Number(purchasePrice) <= 0) errs.purchasePrice = "Ingresa un precio válido";
        if (!salePrice || Number(salePrice) <= 0) errs.salePrice = "Ingresa un precio válido";
        if (stock.trim() !== "" && Number(stock) < 0) errs.stock = "No puede ser negativo";
        if (!minStock || Number(minStock) < 0) errs.minStock = "Requerido";
        if (!categoryId) errs.categoryId = "Requerido";

        setErrors(errs);
        return Object.keys(errs).length === 0;
    };

    const handleSubmit = async () => {
        if (!validate()) return;
        setSubmitting(true);
        setSubmitError(null);
        try {
            const skuValue = sku.trim();
            const product = await ProductService.createProduct({
                name: name.trim(),
                purchasePrice: parseFloat(purchasePrice),
                salePrice: parseFloat(salePrice),
                categoryId: categoryId as number,
                minStock: parseInt(minStock, 10),
                stock: stock.trim() !== "" ? parseInt(stock, 10) : 0,
                ...(skuValue !== "" ? { sku: skuValue } : {}),
            });

            if (imageFiles.length > 0) {
                const ok = await uploadImages(product.id, imageFiles);
                if (!ok) {
                    // El producto ya existe; las imágenes se pueden añadir luego al editarlo.
                    setSubmitError("El producto se creó, pero no se pudieron subir las imágenes. Agrégalas desde la edición del producto.");
                    onSuccess();
                    return;
                }
            }

            onSuccess();
            handleClose();
        } catch (err) {
            console.error("[CreateProduct]", err);
            if (axios.isAxiosError(err) && err.response?.status === 409) {
                setSubmitError(err.response.data?.message ?? "Ya existe un producto con ese nombre o SKU.");
            } else {
                setSubmitError("Ocurrió un error al crear el producto. Verifica los datos e intenta de nuevo.");
            }
        } finally {
            setSubmitting(false);
        }
    };

    const firstImage = imagePreviews[0];
    const restImages = imagePreviews.slice(1);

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
                        Nuevo producto
                    </Typography>
                    <IconButton size="small" onClick={handleClose} disabled={submitting} aria-label="Cerrar">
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
                                        placeholder="Ej. Polera básica algodón"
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
                                            getOptionLabel={(option) => option.name}
                                            getOptionKey={(option) => option.id}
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
                                        label="Stock inicial"
                                        value={stock}
                                        onChange={(e) => setStock(e.target.value)}
                                        fullWidth
                                        size="small"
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
                        <SectionTitle sx={{ mb: 0.5 }}>Imágenes (opcional)</SectionTitle>
                        <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
                            La primera foto será la principal. Usa la estrella vacía en otra miniatura para colocarla primero.
                        </Typography>
                        <input
                            id={IMAGE_INPUT_ID}
                            type="file"
                            accept="image/*"
                            multiple
                            hidden
                            onChange={handleImageChange}
                        />
                        <Box sx={{ display: "flex", flexWrap: "wrap", gap: 2.5, alignItems: "flex-start" }}>
                            {!firstImage ? (
                                <ProductPrimaryImageDropSlot
                                    inputId={IMAGE_INPUT_ID}
                                    onDropFiles={addImages}
                                    disabled={submitting}
                                />
                            ) : (
                                <ProductImageThumb
                                    size={PRODUCT_PRIMARY_IMAGE_SIZE}
                                    src={firstImage.url}
                                    alt={firstImage.name}
                                    isMain
                                    onExpand={() => setImageLightbox({ src: firstImage.url, alt: firstImage.name })}
                                    onRemove={() => removeImageAt(0)}
                                />
                            )}
                            {restImages.map((p, i) => (
                                <ProductImageThumb
                                    key={`${p.name}-${i + 1}`}
                                    src={p.url}
                                    alt={p.name}
                                    onExpand={() => setImageLightbox({ src: p.url, alt: p.name })}
                                    onRemove={() => removeImageAt(i + 1)}
                                    onSetAsMain={() => makeImageMain(i + 1)}
                                    setAsMainDisabled={submitting}
                                />
                            ))}
                            {firstImage ? (
                                <ProductAddMoreImagesButton inputId={IMAGE_INPUT_ID} disabled={submitting} />
                            ) : null}
                        </Box>
                    </Box>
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
                    <Button variant="outlined" onClick={handleClose} disabled={submitting}>
                        Cancelar
                    </Button>
                    <Button
                        onClick={handleSubmit}
                        variant="contained"
                        disabled={submitting}
                        startIcon={submitting ? <CircularProgress size={16} color="inherit" /> : <SaveRoundedIcon />}
                    >
                        {submitting ? "Guardando..." : "Crear producto"}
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
