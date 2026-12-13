package com.sam.erp.usuarios.dto;

import java.time.OffsetDateTime;

/**
 * Result of a successful login.
 *
 * @param token    send it as "Authorization: Bearer &lt;token&gt;" on every request
 * @param tipo     always "Bearer"
 * @param expiraEn when the token stops working (Honduras time)
 * @param usuario  the logged-in account
 */
public record LoginResponse(String token, String tipo, OffsetDateTime expiraEn, UsuarioResponse usuario) {
}
