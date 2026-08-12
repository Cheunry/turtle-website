package com.novel.config.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class InternalRequestSignatureTest {
    private static final String SECRET = "0123456789abcdef0123456789abcdef";

    @Test
    void signatureBindsMethodPathTimestampAndNonce() {
        String signature = InternalRequestSignature.sign(SECRET, "GET", "/api/inner/user/identities/7",
                "1000", "nonce-1234567890");
        assertTrue(InternalRequestSignature.matches(signature, signature));
        assertFalse(InternalRequestSignature.matches(signature,
                InternalRequestSignature.sign(SECRET, "POST", "/api/inner/user/identities/7",
                        "1000", "nonce-1234567890")));
        assertFalse(InternalRequestSignature.matches(signature,
                InternalRequestSignature.sign(SECRET, "GET", "/api/inner/user/identities/8",
                        "1000", "nonce-1234567890")));
    }
}
