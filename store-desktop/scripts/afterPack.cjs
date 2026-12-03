// electron-builder omite node_modules y carpetas ocultas (.next) en extraResources.
// El servidor de Next standalone necesita ambos: se copia el frontend completo aquí,
// después de empaquetar y antes de crear el instalador.
const fs = require("fs");
const path = require("path");

exports.default = async function afterPack(context) {
    const src = path.join(__dirname, "..", "build-resources", "frontend");
    const resources = context.packager.platform.name === "mac"
        ? path.join(context.appOutDir, `${context.packager.appInfo.productFilename}.app`, "Contents", "Resources")
        : path.join(context.appOutDir, "resources");
    const dest = path.join(resources, "frontend");
    fs.rmSync(dest, { recursive: true, force: true });
    fs.cpSync(src, dest, { recursive: true });
    if (!fs.existsSync(path.join(dest, "node_modules", "next")) || !fs.existsSync(path.join(dest, ".next"))) {
        throw new Error("afterPack: el frontend copiado está incompleto");
    }
    console.log("  • frontend copiado a", dest);
};
