export interface Sede {
    id: number;
    nombre: string;
    direccion?: string | null;
    telefono?: string | null;
    /** Código de establecimiento SUNAT (0000 = domicilio fiscal). */
    codigoEstablecimiento: string;
    /** Cajas (puntos de emisión) de la sede; cada una tiene sus series SUNAT. */
    cajas: number;
    isActive: boolean;
    /** Usuarios activos asignados. */
    usuarios: number;
    createdAt: string;
}

export interface SedeRequest {
    nombre: string;
    direccion?: string;
    telefono?: string;
    codigoEstablecimiento: string;
}
