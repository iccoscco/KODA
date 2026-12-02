# sunat-service

Servicio **interno** de facturación electrónica (Greenter) para KODA. Recibe JSON del backend Java,
construye el XML UBL 2.1, lo firma y lo envía a SUNAT. **Solo ambiente BETA.**

## Seguridad

- Certificado digital: carpeta `certs/` (ignorada por git, montada **solo lectura**, nunca dentro de la imagen).
- Sin puertos publicados en `docker-compose.yml`: solo el backend lo alcanza por la red interna.
- Todas las rutas (menos `/health`) exigen la cabecera `X-Service-Token` (`SUNAT_SERVICE_TOKEN`).
- Cambia `SUNAT_SERVICE_TOKEN` fuera de desarrollo.

## Credenciales de prueba (por defecto)

| Variable | Valor |
|---|---|
| `SUNAT_RUC` | `20000000001` |
| `SUNAT_SOL_USER` | `MODDATOS` |
| `SUNAT_SOL_PASS` | `moddatos` |
| `SUNAT_CERT_FILE` | `LLAMAPECERTIFICADODEMO20203040_cert_out.pem` (en `certs/`) |

Los datos de la empresa (`SUNAT_RAZON_SOCIAL`, `SUNAT_DIRECCION`, `SUNAT_UBIGEO`, ...) también tienen
valores de prueba; ver `src/Config.php`.

## Endpoints (POST, JSON)

| Ruta | Uso |
|---|---|
| `/invoice` | Factura (01) o boleta (03) individual |
| `/summary` | Resumen diario de boletas (estado `1` informar, `3` anular) |
| `/voided` | Comunicación de baja de facturas |
| `/status` | Estado de un ticket (resumen o baja) |
| `/health` | Estado del servicio (sin token) |

## Desarrollo local

```bash
composer install
php -S 127.0.0.1:9090 -t public
```

Requiere PHP 8.1+ con `soap`, `zip`, `openssl` y `dom`.
