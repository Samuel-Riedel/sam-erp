package com.sam.erp.usuarios.dto;

import jakarta.validation.constraints.NotNull;

/** {"activo": false} deactivates an account, {"activo": true} reactivates it. */
public record CambiarEstadoRequest(@NotNull Boolean activo) {
}
