import type { NextConfig } from "next";

const backend = process.env.BACKEND_URL ?? "http://127.0.0.1:8080";

const nextConfig: NextConfig = {
    reactCompiler: true,
    // App de escritorio (caja instalada): servidor autónomo que corre con el Node de Electron.
    output: process.env.NEXT_OUTPUT === "standalone" ? "standalone" : undefined,
    async rewrites() {
        return [
            {
                source: "/api/:path*",
                destination: `${backend.replace(/\/$/, "")}/api/:path*`,
            },
        ];
    },
};

export default nextConfig;
