<?php
declare(strict_types=1);

namespace Koda\Sunat;

use Greenter\Model\Company\Address;
use Greenter\Model\Company\Company;
use Greenter\See;
use Greenter\Ws\Services\SunatEndpoints;

final class SunatFactory
{
    private static ?See $see = null;

    public static function see(): See
    {
        if (self::$see !== null) {
            return self::$see;
        }

        // Bloqueo deliberado: este servicio solo habla con el ambiente BETA.
        $ambiente = Config::env('SUNAT_ENV', 'beta');
        if ($ambiente !== 'beta') {
            throw new \RuntimeException('Este servicio está limitado al ambiente beta de SUNAT.');
        }

        $certPath = Config::certPath();
        if (!is_file($certPath)) {
            throw new \RuntimeException('No se encontró el certificado SUNAT.');
        }
        $cert = file_get_contents($certPath);
        if ($cert === false) {
            throw new \RuntimeException('No se pudo leer el certificado SUNAT.');
        }

        $company = Config::company();
        $see = new See();
        $see->setCertificate($cert);
        $see->setService(SunatEndpoints::FE_BETA);
        $see->setClaveSOL($company['ruc'], Config::solUser(), Config::solPass());

        return self::$see = $see;
    }

    /** @param string|null $codLocal código de establecimiento de la sede (4 dígitos); null = el configurado. */
    public static function company(?string $codLocal = null): Company
    {
        $c = Config::company();
        if ($codLocal !== null && preg_match('/^\d{4}$/', $codLocal)) {
            $c['cod_local'] = $codLocal;
        }
        return (new Company())
            ->setRuc($c['ruc'])
            ->setRazonSocial($c['razon_social'])
            ->setNombreComercial($c['nombre_comercial'])
            ->setAddress(
                (new Address())
                    ->setUbigueo($c['ubigeo'])
                    ->setDepartamento($c['departamento'])
                    ->setProvincia($c['provincia'])
                    ->setDistrito($c['distrito'])
                    ->setUrbanizacion($c['urbanizacion'])
                    ->setDireccion($c['direccion'])
                    ->setCodLocal($c['cod_local'])
            );
    }
}
