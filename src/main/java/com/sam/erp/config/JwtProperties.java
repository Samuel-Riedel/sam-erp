package com.sam.erp.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Login token settings ("sam.jwt.*" in application.yml).
 *
 * @param secret     Base64 key of at least 32 bytes that signs the tokens (JWT_SECRET)
 * @param expiracion how long a token stays valid after login
 */
@ConfigurationProperties("sam.jwt")
public record JwtProperties(String secret, @DefaultValue("12h") Duration expiracion) {
}
