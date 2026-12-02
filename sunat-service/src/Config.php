<?php
declare(strict_types=1);

namespace Koda\Sunat;

/**
 * Configuración del emisor. Lee variables de entorno; si no existen usa los
 * datos de PRUEBA (ambiente beta de SUNAT: RUC 20000000001, usuario MODDATOS).
 *
 * Este servicio SOLO opera en beta. Para pasar a producción hay que quitar
 * el bloqueo en {@see SunatFactory::see()} de forma consciente.
 */
final class Config
{
    public static function env(string $key, string $default): string
    {
        $v = getenv($key);
        return ($v === false || $v === '') ? $default : $v;
    }

    /** @return array<string,string> */
    public static function company(): array
    {
        return [
            'ruc'              => self::env('SUNAT_RUC', '20000000001'),
            'razon_social'     => self::env('SUNAT_RAZON_SOCIAL', 'EMPRESA DE PRUEBA SAC'),
            'nombre_comercial' => self::env('SUNAT_NOMBRE_COMERCIAL', 'EMPRESA PRUEBA'),
            'direccion'        => self::env('SUNAT_DIRECCION', 'AV PRUEBA 123'),
            'ubigeo'           => self::env('SUNAT_UBIGEO', '150101'),
            'departamento'     => self::env('SUNAT_DEPARTAMENTO', 'LIMA'),
            'provincia'        => self::env('SUNAT_PROVINCIA', 'LIMA'),
            'distrito'         => self::env('SUNAT_DISTRITO', 'LIMA'),
            'urbanizacion'     => self::env('SUNAT_URBANIZACION', '-'),
            'cod_local'        => self::env('SUNAT_COD_LOCAL', '0000'),
        ];
    }

    public static function solUser(): string
    {
        return self::env('SUNAT_SOL_USER', 'MODDATOS');
    }

    public static function solPass(): string
    {
        return self::env('SUNAT_SOL_PASS', 'moddatos');
    }

    public static function certPath(): string
    {
        $file = basename(self::env('SUNAT_CERT_FILE', 'LLAMAPECERTIFICADODEMO20203040_cert_out.pem'));
        return dirname(__DIR__) . DIRECTORY_SEPARATOR . 'certs' . DIRECTORY_SEPARATOR . $file;
    }

    public static function token(): string
    {
        return self::env('SUNAT_SERVICE_TOKEN', 'dev-token-cambiar');
    }

    public static function dataDir(): string
    {
        $dir = self::env('SUNAT_DATA_DIR', dirname(__DIR__) . DIRECTORY_SEPARATOR . 'data');
        if (!is_dir($dir)) {
            mkdir($dir, 0775, true);
        }
        return $dir;
    }
}
