package com.sam.erp.clientes;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sam.erp.clientes.dto.ActualizarClienteRequest;
import com.sam.erp.clientes.dto.ClienteResponse;
import com.sam.erp.clientes.dto.CrearClienteRequest;
import com.sam.erp.config.ConflictoException;
import com.sam.erp.config.RecursoNoEncontradoException;

/**
 * Customer directory. A customer who stops buying is deactivated with
 * {@code activo = false}. Deleting is only for mistakes (a duplicate, a test
 * record) and only while the customer has no movements: once the kardex points
 * to a customer, that record stays forever (business rule 3).
 */
@Service
public class ClienteService {

	/** Text that is only a phone number: digits, spaces, +, -, dots and brackets. */
	private static final java.util.regex.Pattern PARECE_TELEFONO = java.util.regex.Pattern.compile("^[0-9 +().-]+$");

	/** Fewer digits than this would match too many phones. */
	private static final int MIN_DIGITOS_BUSQUEDA = 3;

	private final ClienteRepository clienteRepository;

	public ClienteService(ClienteRepository clienteRepository) {
		this.clienteRepository = clienteRepository;
	}

	/**
	 * @param texto            part of the name, phone or code (CLI-0001), any case; empty or null for all
	 * @param incluirInactivos also show deactivated customers
	 */
	@Transactional(readOnly = true)
	public List<ClienteResponse> buscar(String texto, boolean incluirInactivos) {
		return clienteRepository.buscar(patronLike(texto), sinTildes(patronLike(texto)), patronDigitos(texto), incluirInactivos).stream()
				.map(ClienteResponse::from)
				.toList();
	}

	@Transactional(readOnly = true)
	public ClienteResponse obtener(Long id) {
		return ClienteResponse.from(cargar(id));
	}

	/** New customer; no cycle given means 30 days. The code CLI-XXXX comes from the database. */
	@Transactional
	public ClienteResponse crear(CrearClienteRequest request) {
		Cliente cliente = new Cliente(request.nombre().strip(), limpiar(request.telefono()), request.tipoCliente(),
				request.frecuenciaRecompraDias(), limpiar(request.direccion()), limpiar(request.notas()));
		// flush so the database fills in codigo_cliente and creado_en before we answer
		return ClienteResponse.from(clienteRepository.saveAndFlush(cliente));
	}

	/**
	 * Replaces the customer's details. A new repurchase cycle applies to future
	 * sales only: reminders already in the kardex keep their date.
	 */
	@Transactional
	public ClienteResponse actualizar(Long id, ActualizarClienteRequest request) {
		Cliente cliente = cargar(id);
		cliente.setNombre(request.nombre().strip());
		cliente.setTelefono(limpiar(request.telefono()));
		cliente.setTipoCliente(request.tipoCliente());
		cliente.setFrecuenciaRecompraDias(request.frecuenciaRecompraDias());
		cliente.setDireccion(limpiar(request.direccion()));
		cliente.setNotas(limpiar(request.notas()));
		cliente.setActivo(request.activo());
		return ClienteResponse.from(cliente);
	}

	/**
	 * Deletes a customer that has no movements (SUPER_USER only, checked in the
	 * controller). With movements: 409, deactivate it instead. The database's
	 * ON DELETE RESTRICT on the kardex backs this up if a sale arrives at the
	 * same moment.
	 */
	@Transactional
	public void borrar(Long id) {
		Cliente cliente = cargar(id);
		if (clienteRepository.tieneMovimientos(id)) {
			throw new ConflictoException("No se puede borrar a " + cliente.getNombre() + " (" + cliente.getCodigoCliente()
					+ "): tiene movimientos en el kardex. Desactívelo en su lugar.");
		}
		clienteRepository.delete(cliente);
		clienteRepository.flush();
	}

	private Cliente cargar(Long id) {
		return clienteRepository.findById(id)
				.orElseThrow(() -> new RecursoNoEncontradoException("No existe el cliente con id " + id + "."));
	}

	/** "Juan" becomes "%juan%"; %, _ and \ typed by the user are matched literally. */
	static String patronLike(String texto) {
		if (texto == null || texto.isBlank()) {
			return "%";
		}
		String escapado = texto.strip().toLowerCase(Locale.ROOT)
				.replace("\\", "\\\\")
				.replace("%", "\\%")
				.replace("_", "\\_");
		return "%" + escapado + "%";
	}

	/**
	 * When the text looks like a phone number (only digits, spaces, +, -, dots
	 * and brackets, at least 3 digits), "%digits%" to compare phones without
	 * their formatting: "+504 9876 5432" gives "%50498765432%". Otherwise null.
	 */
	static String patronDigitos(String texto) {
		if (texto == null || !PARECE_TELEFONO.matcher(texto.strip()).matches()) {
			return null;
		}
		String digitos = texto.replaceAll("\\D", "");
		return digitos.length() >= MIN_DIGITOS_BUSQUEDA ? "%" + digitos + "%" : null;
	}

	private static String limpiar(String texto) {
		return texto == null || texto.isBlank() ? null : texto.strip();
	}

	private static String sinTildes(String patron) {
		return patron == null ? null : Normalizer.normalize(patron, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
	}

}
