import { useState, useEffect, useCallback } from "react";
import { ProductService } from "../services/products.service";
import { Product, PaginatedResponse, Params, CreateProduct, UpdateProduct } from "../types/productsTypes";
import { ProductImageService } from "../services/productsImage.service";
import { CategoryService } from "@/features/categories/services/categories.service";
import { Category } from "@/features/categories/types/categoriesTypes";

// ─── useProducts ───────────────────────────────────────────────────────────────

export function useProducts({ limit, offset, search }: Params = {}) {
    const [data, setData]       = useState<PaginatedResponse<Product> | null>(null);
    const [loading, setLoading] = useState(false);
    const [error, setError]     = useState<string | null>(null);

    const load = useCallback(async () => {
        setLoading(true);
        setError(null);
        try {
            const result = await ProductService.getProducts({ limit, offset, search });
            setData(result);
        } catch (err) {
            console.error("[useProducts]", err);
            setError("Error al cargar los productos.");
        } finally {
            setLoading(false);
        }
    }, [limit, offset, search]);

    const updateRow = useCallback((id: number, changes: Partial<Product>) => {
        setData((prev) => {
            if (!prev) return prev;
            return { ...prev, results: prev.results.map((p) => p.id === id ? { ...p, ...changes } : p) };
        });
    }, []);

    useEffect(() => { load(); }, [load]);

    return { data, loading, error, refetch: load, updateRow };
}

// ─── useCreateProduct ──────────────────────────────────────────────────────────

export function useCreateProduct() {
    const [loading, setLoading] = useState(false);
    const [error, setError]     = useState<string | null>(null);

    const execute = useCallback(async (payload: CreateProduct): Promise<Product | null> => {
        setLoading(true);
        setError(null);
        try {
            return await ProductService.createProduct(payload);
        } catch (err) {
            console.error("[useCreateProduct]", err);
            setError("Error al crear el producto.");
            return null;
        } finally {
            setLoading(false);
        }
    }, []);

    return { execute, loading, error };
}

// ─── useUpdateProduct ──────────────────────────────────────────────────────────

export function useUpdateProduct() {
    const [loading, setLoading] = useState(false);
    const [error, setError]     = useState<string | null>(null);

    const execute = useCallback(async (id: number, payload: UpdateProduct): Promise<Product | null> => {
        setLoading(true);
        setError(null);
        try {
            return await ProductService.updateProduct(id, payload);
        } catch (err) {
            console.error("[useUpdateProduct]", err);
            setError("Error al actualizar el producto.");
            return null;
        } finally {
            setLoading(false);
        }
    }, []);

    return { execute, loading, error };
}

// ─── useStatusProduct ──────────────────────────────────────────────────────────

export function useStatusProduct() {
    const [loading, setLoading] = useState(false);
    const [error, setError]     = useState<string | null>(null);

    const execute = useCallback(async (id: number, isActive: boolean): Promise<Product | null> => {
        setLoading(true);
        setError(null);
        try {
            return await ProductService.statusProduct(id, isActive);
        } catch (err) {
            console.error("[useStatusProduct]", err);
            setError("Error al cambiar el estado del producto.");
            return null;
        } finally {
            setLoading(false);
        }
    }, []);

    return { execute, loading, error };
}

// ─── useDeleteProduct ──────────────────────────────────────────────────────────

export function useDeleteProduct() {
    const [loading, setLoading] = useState(false);
    const [error, setError]     = useState<string | null>(null);

    const execute = useCallback(async (id: number): Promise<boolean> => {
        setLoading(true);
        setError(null);
        try {
            await ProductService.deleteProduct(id);
            return true;
        } catch (err) {
            console.error("[useDeleteProduct]", err);
            setError("Error al eliminar el producto.");
            return false;
        } finally {
            setLoading(false);
        }
    }, []);

    return { execute, loading, error };
}

// ─── useAllCategoriesSelect ────────────────────────────────────────────────────

export function useAllCategoriesSelect(enabled: boolean) {
    const [data, setData]       = useState<Category[]>([]);
    const [loading, setLoading] = useState(false);

    useEffect(() => {
        if (!enabled) return;
        setLoading(true);
        CategoryService.getAllCategories()
            .then(setData)
            .catch((err) => console.error("[useAllCategoriesSelect]", err))
            .finally(() => setLoading(false));
    }, [enabled]);

    return { data, loading };
}

// ─── useUploadProductImages ────────────────────────────────────────────────────

export function useUploadProductImages() {
    const execute = useCallback(async (productId: number, files: File[]): Promise<boolean> => {
        try {
            await ProductImageService.uploadImages(productId, files);
            return true;
        } catch (err) {
            console.error("[useUploadProductImages]", err);
            return false;
        }
    }, []);
    return { execute };
}

// ─── useDeleteProductImage ─────────────────────────────────────────────────────

export function useDeleteProductImage() {
    const [loading, setLoading] = useState(false);

    const execute = useCallback(async (imageId: number): Promise<boolean> => {
        setLoading(true);
        try {
            await ProductImageService.deleteImage(imageId);
            return true;
        } catch (err) {
            console.error("[useDeleteProductImage]", err);
            return false;
        } finally {
            setLoading(false);
        }
    }, []);

    return { execute, loading };
}

// ─── useSetMainProductImage ────────────────────────────────────────────────────

export function useSetMainProductImage() {
    const [loading, setLoading] = useState(false);

    const execute = useCallback(async (imageId: number): Promise<boolean> => {
        setLoading(true);
        try {
            await ProductImageService.setMainImage(imageId);
            return true;
        } catch (err) {
            console.error("[useSetMainProductImage]", err);
            return false;
        } finally {
            setLoading(false);
        }
    }, []);

    return { execute, loading };
}
