package com.sam.erp.clientes;

import java.net.URI;
import java.util.List;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.sam.erp.clientes.dto.ActualizarClienteRequest;
import com.sam.erp.clientes.dto.ClienteResponse;
import com.sam.erp.clientes.dto.CrearClienteRequest;

/**
 * Customer directory. Every logged-in role (USER, ADMIN, SUPER_USER) can look
 * up, register and edit customers (business rule 6: operators keep the
 * customer records), so those need no @PreAuthorize: the URL rule
 * "/api/** needs USER" in SecurityConfig already covers them. Deleting is the
 * exception: SUPER_USER only.
 */
@RestController
@RequestMapping("/api/clientes")
public class ClienteController {

	private final ClienteService clienteService;

	public ClienteController(ClienteService clienteService) {
		this.clienteService = clienteService;
	}

	/**
	 * GET /api/clientes?q=juan&incluirInactivos=false
	 *
	 * @param q                part of the name, phone or code CLI-XXXX (optional)
	 * @param incluirInactivos also deactivated customers
	 */
	@GetMapping
	public List<ClienteResponse> buscar(
			@RequestParam(required = false) String q,
			@RequestParam(defaultValue = "false") boolean incluirInactivos) {
		return clienteService.buscar(q, incluirInactivos);
	}

	@GetMapping("/{id}")
	public ClienteResponse obtener(@PathVariable Long id) {
		return clienteService.obtener(id);
	}

	/** Registers a customer: 201 + Location, with the generated CLI-XXXX code. */
	@PostMapping
	public ResponseEntity<ClienteResponse> crear(@Valid @RequestBody CrearClienteRequest request) {
		ClienteResponse creado = clienteService.crear(request);
		return ResponseEntity.created(URI.create("/api/clientes/" + creado.id())).body(creado);
	}

	/** Replaces contact details, type, repurchase cycle, notes and active flag. The code never changes. */
	@PutMapping("/{id}")
	public ClienteResponse actualizar(@PathVariable Long id, @Valid @RequestBody ActualizarClienteRequest request) {
		return clienteService.actualizar(id, request);
	}

	/** Deletes a customer with no movements: 204. With movements 409, missing 404, not SUPER_USER 403. */
	@DeleteMapping("/{id}")
	@PreAuthorize("hasRole('SUPER_USER')")
	public ResponseEntity<Void> borrar(@PathVariable Long id) {
		clienteService.borrar(id);
		return ResponseEntity.noContent().build();
	}

}
