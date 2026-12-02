import { ApiService } from "@/shared/services/api.service";
import { Product } from "../types/productsTypes";

export const ProductImageService = {
    uploadImages: async (productId: number, files: File[]): Promise<Product> => {
        const formData = new FormData();
        files.forEach((f) => formData.append("files", f));
        const response = await ApiService.post<Product>(`/products/${productId}/images`, formData);
        return response.data;
    },

    deleteImage: async (imageId: number): Promise<void> => {
        await ApiService.delete<void>(`/products/images/${imageId}`);
    },

    /** Marca la imagen como principal del producto (el resto deja de serlo). */
    setMainImage: async (imageId: number): Promise<void> => {
        await ApiService.patch(`/products/images/${imageId}/main`);
    },
};
