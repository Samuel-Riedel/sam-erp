package com.sam.erp.clientes.dto;

import java.time.OffsetDateTime;

import com.sam.erp.clientes.Cliente;
import com.sam.erp.clientes.TipoCliente;

/** A customer as the API shows it. */
public record ClienteResponse(
		Long id,
		String codigoCliente,
		String nombre,
		String telefono,
		TipoCliente tipoCliente,
		int frecuenciaRecompraDias,
		String direccion,
		String notas,
		boolean activo,
		OffsetDateTime creadoEn) {

	public static ClienteResponse from(Cliente cliente) {
		return new ClienteResponse(
				cliente.getId(),
				cliente.getCodigoCliente(),
				cliente.getNombre(),
				cliente.getTelefono(),
				cliente.getTipoCliente(),
				cliente.getFrecuenciaRecompraDias(),
				cliente.getDireccion(),
				cliente.getNotas(),
				cliente.isActivo(),
				cliente.getCreadoEn());
	}

}
