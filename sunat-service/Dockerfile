FROM php:8.3-cli-alpine

RUN apk add --no-cache libxml2-dev libzip-dev oniguruma-dev openssl-dev \
    && docker-php-ext-install soap zip

COPY --from=composer:2 /usr/bin/composer /usr/bin/composer
WORKDIR /app
COPY composer.json ./
RUN composer install --no-dev --no-interaction --no-progress --optimize-autoloader
COPY src ./src
COPY public ./public

# Los certificados NO se copian a la imagen: se montan como volumen de solo lectura.
# El servidor embebido de PHP atiende una petición a la vez: varios workers evitan que una consulta
# lenta a SUNAT bloquee las demás.
ENV PHP_CLI_SERVER_WORKERS=4
EXPOSE 9090
CMD ["php", "-S", "0.0.0.0:9090", "-t", "public"]
