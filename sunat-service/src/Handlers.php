<?php
declare(strict_types=1);

namespace Koda\Sunat;

use Greenter\Model\Client\Client;
use Greenter\Model\Sale\FormaPagos\FormaPagoContado;
use Greenter\Model\Sale\Invoice;
use Greenter\Model\Sale\SaleDetail;
use Greenter\Model\Summary\Summary;
use Greenter\Model\Summary\SummaryDetail;
use Greenter\Model\Voided\Voided;
use Greenter\Model\Voided\VoidedDetail;

/**
 * Casos de uso: cada método recibe el JSON de KODA y devuelve un arreglo
 * serializable. Los importes ya vienen calculados por el backend (Java).
 */
final class Handlers
{
    private const TZ = 'America/Lima';

    /** Factura (01) enviada de inmediato. También sirve para boleta enviada individualmente. */
    public static function invoice(array $in): array
    {
        $tipoDoc = (string) ($in['tipoDoc'] ?? '');
        if (!in_array($tipoDoc, ['01', '03'], true)) {
            throw new \InvalidArgumentException('tipoDoc debe ser 01 o 03.');
        }
        $cliente = $in['cliente'] ?? [];
        if ($tipoDoc === '01') {
            if ((string) ($cliente['tipoDoc'] ?? '') !== '6' || !preg_match('/^\d{11}$/', (string) ($cliente['numero'] ?? ''))) {
                throw new \InvalidArgumentException('La factura requiere cliente con RUC de 11 dígitos.');
            }
            if (trim((string) ($cliente['nombre'] ?? '')) === '') {
                throw new \InvalidArgumentException('La factura requiere razón social del cliente.');
            }
        }
        if (empty($in['items'])) {
            throw new \InvalidArgumentException('El comprobante no tiene ítems.');
        }

        $sumGravada = 0.0; $sumExonerada = 0.0; $sumIgv = 0.0; $sumTotal = 0.0;
        $details = [];
        foreach ($in['items'] as $it) {
            $qty = (float) $it['cantidad'];
            if ($qty <= 0) {
                continue;
            }
            $afe = (string) ($it['tipAfeIgv'] ?? '10');
            if (!in_array($afe, ['10', '20'], true)) {
                throw new \InvalidArgumentException('Afectación IGV inválida (solo 10 o 20).');
            }
            $base  = round((float) $it['baseIgv'], 2);
            $igv   = round((float) $it['igv'], 2);
            $total = round((float) $it['total'], 2);

            if ($afe === '20') {
                $sumExonerada += $base;
            } else {
                $sumGravada += $base;
            }
            $sumIgv += $igv;
            $sumTotal += $total;

            $details[] = (new SaleDetail())
                ->setCodProducto((string) ($it['codigo'] ?? 'PROD'))
                ->setUnidad((string) ($it['unidad'] ?? 'NIU'))
                ->setCantidad($qty)
                ->setMtoValorUnitario((float) $it['valorUnitario'])
                ->setDescripcion((string) $it['descripcion'])
                ->setMtoBaseIgv($base)
                ->setMtoValorVenta($base)
                ->setPorcentajeIgv($afe === '20' ? 0.00 : 18.00)
                ->setIgv($igv)
                ->setTipAfeIgv($afe)
                ->setTotalImpuestos($igv)
                ->setMtoPrecioUnitario(round($total / $qty, 2));
        }
        if (!$details) {
            throw new \InvalidArgumentException('No hay ítems válidos.');
        }

        $gravado = round($sumGravada, 2);
        $exonerado = round($sumExonerada, 2);
        $igvTotal = round($sumIgv, 2);
        $total = round($sumTotal, 2);

        $invoice = (new Invoice())
            ->setUblVersion('2.1')
            ->setTipoOperacion('0101')
            ->setTipoDoc($tipoDoc)
            ->setSerie((string) $in['serie'])
            ->setCorrelativo((string) $in['correlativo'])
            ->setFechaEmision(self::fecha($in['fechaEmision'] ?? null))
            ->setTipoMoneda('PEN')
            ->setCompany(SunatFactory::company(isset($in['codLocal']) ? (string) $in['codLocal'] : null))
            ->setClient(
                (new Client())
                    ->setTipoDoc((string) ($cliente['tipoDoc'] ?? '0'))
                    ->setNumDoc((string) ($cliente['numero'] ?? '-'))
                    ->setRznSocial((string) ($cliente['nombre'] ?? 'CLIENTES VARIOS'))
            )
            ->setMtoOperGravadas($gravado)
            ->setMtoOperExoneradas($exonerado)
            ->setMtoIGV($igvTotal)
            ->setTotalImpuestos($igvTotal)
            ->setValorVenta(round($gravado + $exonerado, 2))
            ->setSubTotal($total)
            ->setMtoImpVenta($total)
            ->setFormaPago(new FormaPagoContado())
            ->setDetails($details);

        $see = SunatFactory::see();
        $result = $see->send($invoice);
        $xml = (string) $see->getFactory()->getLastXml();

        $out = [
            'nombre' => $invoice->getName(),
            'xml'    => base64_encode($xml),
            'hash'   => self::digest($xml),
        ];

        if ($result->isSuccess()) {
            $cdr = $result->getCdrResponse();
            return $out + [
                'success'     => true,
                'aceptado'    => $cdr->isAccepted(),
                'code'        => (string) $cdr->getCode(),
                'description' => (string) $cdr->getDescription(),
                'cdr'         => base64_encode((string) $result->getCdrZip()),
            ];
        }

        $err = $result->getError();
        self::failOnTransport($err);
        return $out + [
            'success'     => false,
            'aceptado'    => false,
            'code'        => (string) $err->getCode(),
            'description' => (string) $err->getMessage(),
        ];
    }

    /**
     * Resumen diario de boletas. Cada boleta lleva estado '1' (adicionar) o
     * '3' (anular). Devuelve el ticket para consultar luego.
     */
    public static function summary(array $in): array
    {
        $details = [];
        foreach ($in['boletas'] ?? [] as $b) {
            $details[] = (new SummaryDetail())
                ->setTipoDoc('03')
                ->setSerieNro($b['serie'] . '-' . str_pad((string) $b['correlativo'], 8, '0', STR_PAD_LEFT))
                ->setEstado((string) ($b['estado'] ?? '1'))
                ->setClienteTipo((string) ($b['clienteTipo'] ?: '1'))
                ->setClienteNro((string) ($b['clienteNumero'] ?: '00000000'))
                ->setTotal(round((float) $b['total'], 2))
                ->setMtoOperGravadas(round((float) $b['gravada'], 2))
                ->setMtoOperExoneradas(round((float) $b['exonerada'], 2))
                ->setMtoIGV(round((float) $b['igv'], 2))
                ->setPorcentajeIgv(18.00);
        }
        if (!$details) {
            throw new \InvalidArgumentException('El resumen no tiene boletas.');
        }

        $summary = (new Summary())
            ->setFecGeneracion(self::fecha($in['fechaGeneracion'] ?? null))
            ->setFecResumen(self::fecha($in['fechaResumen'] ?? null))
            ->setCorrelativo((string) $in['correlativo'])
            ->setCompany(SunatFactory::company())
            ->setDetails($details);

        $see = SunatFactory::see();
        $res = $see->send($summary);
        $xml = (string) $see->getFactory()->getLastXml();

        $out = ['nombre' => $summary->getName(), 'xml' => base64_encode($xml)];
        if (!$res->isSuccess()) {
            $err = $res->getError();
            self::failOnTransport($err);
            return $out + ['success' => false, 'code' => (string) $err->getCode(), 'description' => (string) $err->getMessage()];
        }
        return $out + ['success' => true, 'ticket' => (string) $res->getTicket()];
    }

    /** Comunicación de baja de facturas. */
    public static function voided(array $in): array
    {
        $details = [];
        foreach ($in['items'] ?? [] as $i) {
            $details[] = (new VoidedDetail())
                ->setTipoDoc((string) ($i['tipoDoc'] ?? '01'))
                ->setSerie((string) $i['serie'])
                ->setCorrelativo((string) $i['correlativo'])
                ->setDesMotivoBaja((string) ($i['motivo'] ?? 'ANULACION DE LA OPERACION'));
        }
        if (!$details) {
            throw new \InvalidArgumentException('La baja no tiene comprobantes.');
        }

        $voided = (new Voided())
            ->setCorrelativo((string) $in['correlativo'])
            ->setFecGeneracion(self::fecha($in['fechaGeneracion'] ?? null))
            ->setFecComunicacion(self::fecha($in['fechaComunicacion'] ?? null))
            ->setCompany(SunatFactory::company())
            ->setDetails($details);

        $see = SunatFactory::see();
        $res = $see->send($voided);
        $xml = (string) $see->getFactory()->getLastXml();

        $out = ['nombre' => $voided->getName(), 'xml' => base64_encode($xml)];
        if (!$res->isSuccess()) {
            $err = $res->getError();
            self::failOnTransport($err);
            return $out + ['success' => false, 'code' => (string) $err->getCode(), 'description' => (string) $err->getMessage()];
        }
        return $out + ['success' => true, 'ticket' => (string) $res->getTicket()];
    }

    /** Consulta el estado de un ticket (resumen o baja). */
    public static function status(array $in): array
    {
        // Como jyza: la consulta se puede repetir sin riesgo, mejor no esperar el minuto completo.
        ini_set('default_socket_timeout', '25');
        $ticket = (string) ($in['ticket'] ?? '');
        if ($ticket === '') {
            throw new \InvalidArgumentException('Falta el ticket.');
        }
        $status = SunatFactory::see()->getStatus($ticket);

        if (!$status->isSuccess()) {
            $err = $status->getError();
            // 98 = en proceso; un error de transporte (HTTP, timeout...) tampoco es rechazo.
            return [
                'success'     => false,
                // Sin CDR no hay veredicto: los rechazos de SUNAT llegan dentro del CDR.
                'enProceso'   => true,
                'code'        => (string) $err?->getCode(),
                'description' => (string) $err?->getMessage(),
            ];
        }

        $cdr = $status->getCdrResponse();
        return [
            'success'     => true,
            'aceptado'    => $cdr->isAccepted(),
            'code'        => (string) $cdr->getCode(),
            'description' => (string) $cdr->getDescription(),
            'cdr'         => base64_encode((string) $status->getCdrZip()),
        ];
    }

    /**
     * Los errores propios de SUNAT traen código numérico (0100, 1033...). Un código no
     * numérico (HTTP, WSDL...) es un fallo de comunicación: NO es un rechazo del comprobante.
     */
    private static function isTransportError(?object $err): bool
    {
        $code = (string) $err?->getCode();
        $msg = strtolower((string) $err?->getMessage());
        if ($code === '' || !ctype_digit($code)) {
            return true;
        }
        // Fallos de la pasarela de SUNAT (no del comprobante).
        return in_array($code, ['200', '500', '502', '503', '504'], true)
            || str_contains($msg, 'backside')
            || str_contains($msg, 'timeout')
            || str_contains($msg, 'temporar');
    }

    /** @throws \RuntimeException si el error es de transporte (se reintentará). */
    private static function failOnTransport(?object $err): void
    {
        if (self::isTransportError($err)) {
            throw new \RuntimeException('Comunicación con SUNAT: ' . (string) $err?->getCode() . ' ' . (string) $err?->getMessage());
        }
    }

    private static function fecha(?string $iso): \DateTime
    {
        $tz = new \DateTimeZone(self::TZ);
        return $iso ? new \DateTime($iso, $tz) : new \DateTime('now', $tz);
    }

    private static function digest(string $xml): ?string
    {
        libxml_use_internal_errors(true);
        $doc = simplexml_load_string($xml);
        if ($doc === false) {
            return null;
        }
        foreach ($doc->getNamespaces(true) as $prefix => $ns) {
            $doc->registerXPathNamespace($prefix ?: 'default', $ns);
        }
        $nodes = $doc->xpath('//ds:DigestValue');
        return $nodes ? (string) $nodes[0] : null;
    }
}
