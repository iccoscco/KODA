package com.yisus.store_backend.auth.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * Tokens revocados (logout). En la nube se guardan en Redis; en la caja instalada
 * (perfil edge, sin Redis) se guardan en memoria: es un solo proceso y basta.
 */
@Slf4j
@Service
public class TokenBlacklistService {
    private final ObjectProvider<StringRedisTemplate> redisProvider;
    private final JwtService jwtService;
    private final boolean useRedis;
    /** token -> instante (ms) en que expira. Solo en modo memoria. */
    private final Map<String, Long> memory = new ConcurrentHashMap<>();

    public TokenBlacklistService(ObjectProvider<StringRedisTemplate> redisProvider,
                                 JwtService jwtService,
                                 @Value("${app.token-blacklist.store:redis}") String store) {
        this.redisProvider = redisProvider;
        this.jwtService = jwtService;
        this.useRedis = !"memory".equalsIgnoreCase(store);
    }

    public void blacklistToken(String token) {
        if (token == null || token.isBlank()) {
            return;
        }
        try {
            long expiration = jwtService.getExpirationTime(token);
            if (expiration <= 0) {
                return; // Token ya expirado: no es necesario blacklistearlo
            }
            if (useRedis) {
                redisProvider.getObject().opsForValue().set(
                        "blacklist:" + token, "true", expiration, TimeUnit.MILLISECONDS);
            } else {
                long now = System.currentTimeMillis();
                memory.entrySet().removeIf(e -> e.getValue() <= now);
                memory.put(token, now + expiration);
            }
            log.debug("Token blacklisted with TTL: {}ms", expiration);
        } catch (Exception e) {
            // Redis caído, JWT inválido u otro error: el cliente igual limpia sesión;
            // sin Redis no hay blacklist posible; no bloqueamos el logout.
            log.warn("Could not blacklist token (session still cleared on client): {}", e.toString());
        }
    }

    public boolean isTokenBlacklisted(String token) {
        if (token == null || token.isBlank()) {
            return false;
        }
        if (!useRedis) {
            Long until = memory.get(token);
            return until != null && until > System.currentTimeMillis();
        }
        try {
            return Boolean.TRUE.equals(redisProvider.getObject().hasKey("blacklist:" + token));
        } catch (Exception e) {
            log.warn("Redis unavailable while checking blacklist: {}", e.toString());
            return false;
        }
    }
}
