<?php
declare(strict_types=1);

require dirname(__DIR__) . '/vendor/autoload.php';

use Koda\Sunat\Config;
use Koda\Sunat\Handlers;

header('Content-Type: application/json; charset=utf-8');

function respond(int $status, array $body): never
{
    http_response_code($status);
    echo json_encode($body, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
    exit;
}

$path = parse_url($_SERVER['REQUEST_URI'] ?? '/', PHP_URL_PATH);
$method = $_SERVER['REQUEST_METHOD'] ?? 'GET';

if ($path === '/health') {
    respond(200, ['status' => 'ok', 'ambiente' => 'beta']);
}

// Servicio interno: solo con token compartido.
$token = $_SERVER['HTTP_X_SERVICE_TOKEN'] ?? '';
if (!hash_equals(Config::token(), $token)) {
    respond(401, ['error' => 'No autorizado']);
}

if ($method !== 'POST') {
    respond(405, ['error' => 'Método no permitido']);
}

$input = json_decode((string) file_get_contents('php://input'), true);
if (!is_array($input)) {
    respond(400, ['error' => 'JSON inválido']);
}

$routes = [
    '/invoice' => [Handlers::class, 'invoice'],
    '/summary' => [Handlers::class, 'summary'],
    '/voided'  => [Handlers::class, 'voided'],
    '/status'  => [Handlers::class, 'status'],
];

if (!isset($routes[$path])) {
    respond(404, ['error' => 'Ruta no encontrada']);
}

try {
    respond(200, call_user_func($routes[$path], $input));
} catch (\InvalidArgumentException $e) {
    respond(422, ['error' => $e->getMessage()]);
} catch (\Throwable $e) {
    error_log('[sunat-service] ' . $e::class . ': ' . $e->getMessage());
    respond(502, ['error' => 'Error al comunicarse con SUNAT', 'detail' => $e->getMessage()]);
}
