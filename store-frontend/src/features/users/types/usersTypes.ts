export interface User {
    id: string;
    name: string;
    email: string;
    avatarUrl?: string | null;
    role: string;
    permissions: string[];
    permissionsCount: number;
    /** Sede del usuario; null = superadmin (todas las sedes). */
    sedeId?: number | null;
    sedeNombre?: string | null;
    /** true = SUPERADMIN: ve y administra todas las sedes. */
    superAdmin?: boolean;
    isActive: boolean;
    createdAt: string;
    updatedAt: string;
}

export interface PaginatedResponse<T> {
    count: number;
    next: string | null;
    previous: string | null;
    results: T[];
}

export interface Params {
    limit?: number;
    offset?: number;
    search?: string;
}

export interface UserCreate {
    name: string;
    email: string;
    password: string;
    roleId: number;
    /** Obligatoria para el superadmin; un administrador de sede crea siempre en la suya. */
    sedeId?: number;
}

export interface UserUpdate {
    name?: string;
    email?: string;
    roleId?: number;
    /** Solo el superadmin puede cambiarla. */
    sedeId?: number;
}