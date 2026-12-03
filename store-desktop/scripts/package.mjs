// Genera el instalador NSIS con electron-builder.
//
// KODA_UPDATE_URL (opcional): dirección donde se publican las versiones, p. ej.
//   https://mitienda.com/api/updates
// Si se define, las cajas buscan actualizaciones ahí al abrir la app, las descargan en
// segundo plano y las instalan al cerrarla. Publicar = copiar a esa carpeta del servidor
// latest.yml, "KODA Caja Setup X.Y.Z.exe" y su .blockmap (están en dist/).

import { build, Platform } from "electron-builder";

const updateUrl = process.env.KODA_UPDATE_URL?.trim();

await build({
    targets: Platform.WINDOWS.createTarget("nsis"),
    config: updateUrl
        ? { publish: [{ provider: "generic", url: updateUrl.replace(/\/$/, "") }] }
        : { publish: null },
    publish: "never",
});

console.log(updateUrl
    ? `\nInstalador listo en dist/. Actualizaciones desde: ${updateUrl}`
    : "\nInstalador listo en dist/ (sin actualización automática: define KODA_UPDATE_URL).");
