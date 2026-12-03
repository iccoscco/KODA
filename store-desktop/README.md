# KODA Caja (app instalada)

App de escritorio para la PC de la caja. Vende **con o sin internet**: guarda todo en una base
SQLite local y lo sube a la nube cuando hay conexión. Ver el diseño en el commit
"Modo offline: caja instalada con SQLite y sincronización con la nube".

## Qué hay dentro del instalador

| Recurso | Qué es |
|---|---|
| `resources/jre` | Java 21 reducido (jlink): la PC no necesita Java instalado |
| `resources/backend/store-backend.jar` | El mismo backend de la nube, en perfil `edge` (SQLite, sin Redis, sin envío a SUNAT) |
| `resources/frontend` | El mismo frontend, compilado con `NEXT_PUBLIC_KODA_EDGE=1` (asistente de vinculación + indicador de sincronización) |

Al abrirse, la app levanta el backend en `127.0.0.1:18080` y el frontend en `127.0.0.1:17300`
(solo accesibles desde esa PC) y muestra la ventana.

Datos de la caja: `%APPDATA%\KODA Caja\data`
- `koda.db` — base local (no borrar: puede tener ventas que aún no subieron)
- `backups\` — copia automática cada hora (se guardan las últimas 48)
- `logs\backend.log`, `logs\frontend.log`
- `jwt.secret` — clave de sesiones de esta caja (se genera sola)

Desinstalar la app **no** borra estos datos.

## Compilar el instalador

Requisitos: Maven, Node 22 y un **JDK 21** (para jlink).

```powershell
cd store-desktop
npm install
$env:KODA_JDK = "C:\ruta\al\jdk-21"
$env:KODA_UPDATE_URL = "https://mitienda.com/api/updates"   # opcional: actualización automática
npm run dist
```

Resultado en `dist\`: `KODA Caja Setup <versión>.exe`, su `.blockmap` y `latest.yml`.

`npm run prepare-resources` solo arma `build-resources/` (opciones: `--skip-backend`,
`--skip-frontend`, `--skip-jre`); `npm run package` solo genera el instalador;
`npm start` abre la app sin empaquetar, usando `build-resources/`.

## Publicar una versión nueva (actualización automática)

Las cajas instaladas con `KODA_UPDATE_URL` buscan versiones al abrirse y cada 6 horas, las
descargan en segundo plano y las instalan **al cerrar la app** (no interrumpen la venta).

1. Subir `"version"` en `package.json` (p. ej. 1.0.0 → 1.0.1).
2. `npm run dist` con el mismo `KODA_UPDATE_URL`.
3. Copiar `latest.yml`, `KODA Caja Setup 1.0.1.exe` y `KODA Caja Setup 1.0.1.exe.blockmap` a la
   carpeta de actualizaciones del servidor (`./desktop-updates` junto al `docker-compose.yml`;
   el backend la sirve en `/api/updates/`). Conservar los `.blockmap` de versiones anteriores
   permite que las cajas bajen solo la diferencia.

Registro en cada caja: `%APPDATA%\KODA Caja\data\logs\updater.log`.

## Cambios en la base de datos de la caja

El SQLite de la caja usa migraciones Flyway en `store-backend/src/main/resources/db/edge/`.
**Todo cambio en una entidad JPA necesita su `V<n>__descripcion.sql` para SQLite**, además del
cambio en la nube. El test `EdgeSchemaMigrationTest` falla y dice qué tabla o columna falta:

```powershell
cd store-backend
mvn test -Dtest=EdgeSchemaMigrationTest
```

## Primer uso en la tienda

1. Instalar y abrir **KODA Caja**. Aparece "Configurar esta caja".
2. Escribir la dirección del sistema web, el correo y la contraseña de un administrador
   (SUPERADMIN o con permiso `settings.update`). Requiere internet solo esta vez.
3. Elegir qué caja es este equipo. Si la caja tiene una sesión abierta **desde la web**,
   hay que cerrarla allí primero.
4. La app descarga catálogo, usuarios y configuración, y pasa al login normal.

Desde ese momento esa caja solo se opera desde este equipo (la web no puede vender en ella),
porque el equipo es dueño de sus correlativos y de su saldo.

## En el día a día

- Indicador arriba a la derecha: **En línea**, **Sin internet · N por subir** o
  **Revisar sincronización** (la nube rechazó un cambio: ver el detalle y avisar a soporte).
- Productos, precios, usuarios, roles y configuración se editan **en la web**; llegan a la caja
  en hasta 1 minuto. En la caja son de solo lectura.
- Sin internet se puede vender aunque el stock local no alcance (la otra caja pudo vender sin
  que esta lo sepa); la nube consolida el stock real al sincronizar.
- Boletas y facturas se numeran en la caja con sus series y se envían a SUNAT desde la nube
  cuando llegan.

## Pendiente

- Firma de código: requiere un certificado de firma (OV o EV) a nombre de la empresa. Sin él,
  Windows SmartScreen muestra "Windows protegió su PC" al instalar (Más información →
  Ejecutar de todas formas). Con el certificado se define `CSC_LINK` y `CSC_KEY_PASSWORD`
  antes de `npm run dist` y electron-builder firma solo.
- Ícono: `build/icon.png` es provisional; reemplazarlo por el logo (PNG de 512×512).
