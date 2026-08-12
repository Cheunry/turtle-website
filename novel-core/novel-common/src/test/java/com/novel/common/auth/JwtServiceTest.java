package com.novel.common.auth;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.*;

class JwtServiceTest {

    @Test
    void acceptsOnlyCorrectSignatureAndSystemIdentity() throws Exception {
        JwtService service = configured("0123456789abcdef0123456789abcdef", 60_000L);
        String token = service.generateToken(42L, "AUTHOR");

        assertEquals(42L, service.parseToken(token, "AUTHOR"));
        assertNull(service.parseToken(token, "USER"));

        JwtService attacker = configured("abcdef0123456789abcdef0123456789", 60_000L);
        assertNull(attacker.parseToken(token, "AUTHOR"));
    }

    @Test
    void expiredTokenAndUnsafeConfigurationAreRejected() throws Exception {
        JwtService expired = configured("0123456789abcdef0123456789abcdef", -1L);
        assertNull(expired.parseToken(expired.generateToken(42L, "AUTHOR"), "AUTHOR"));

        JwtService unsafe = configuredWithoutValidation("short", 60_000L);
        assertThrows(IllegalStateException.class, unsafe::validateConfiguration);
    }

    private static JwtService configured(String secret, long expiration) throws Exception {
        JwtService service = configuredWithoutValidation(secret, expiration);
        service.validateConfiguration();
        return service;
    }

    private static JwtService configuredWithoutValidation(String secret, long expiration) throws Exception {
        JwtService service = new JwtService();
        set(service, "secret", secret);
        set(service, "expiration", expiration);
        return service;
    }

    private static void set(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
}
