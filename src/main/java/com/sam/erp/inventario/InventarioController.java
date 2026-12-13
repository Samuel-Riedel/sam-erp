package com.sam.erp.inventario;

import java.net.URI;
import java.util.List;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.sam.erp.inventario.dto.ActualizarProductoRequest;
import com.sam.erp.inventario.dto.CrearProductoRequest;
import com.sam.erp.inventario.dto.MovimientoResponse;
import com.sam.erp.inventario.dto.ProductoResponse;
import com.sam.erp.inventario.dto.RegistrarMovimientoRequest;

/**
 * Product catalogue and stock movements. Every logged-in role can look at
 * products and record entries and exits; only ADMIN and SUPER_USER create or
 * edit products (decided with the owner, 2026-12-13).
 */
@RestController
@RequestMapping("/api")
public class InventarioController {

	private final InventarioService inventarioService;

	public InventarioController(InventarioService inventarioService) {
		this.inventarioService = inventarioService;
	}

	/**
	 * GET /api/productos?q=jabon&stockBajo=true&incluirInactivos=false
	 *
	 * @param q                part of the name or SKU (optional)
	 * @param stockBajo        only products at or below their minimum stock
	 * @param incluirInactivos also deactivated products
	 */
	@GetMapping("/productos")
	public List<ProductoResponse> buscar(
			@RequestParam(required = false) String q,
			@RequestParam(defaultValue = "false") boolean stockBajo,
			@RequestParam(defaultValue = "false") boolean incluirInactivos) {
		return inventarioService.buscarProductos(q, stockBajo, incluirInactivos);
	}

	@GetMapping("/productos/{id}")
	public ProductoResponse obtener(@PathVariable Long id) {
		return inventarioService.obtenerProducto(id);
	}

	/** Creates a product with stock 0: 201 + Location. */
	@PostMapping("/productos")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<ProductoResponse> crear(@Valid @RequestBody CrearProductoRequest request) {
		ProductoResponse creado = inventarioService.crearProducto(request);
		return ResponseEntity.created(URI.create("/api/productos/" + creado.id())).body(creado);
	}

	/** Replaces name, presentation, minimum stock and active flag. Never touches stock. */
	@PutMapping("/productos/{id}")
	@PreAuthorize("hasRole('ADMIN')")
	public ProductoResponse actualizar(@PathVariable Long id, @Valid @RequestBody ActualizarProductoRequest request) {
		return inventarioService.actualizarProducto(id, request);
	}

	/**
	 * Records a stock entry or exit (every logged-in role). The user is taken
	 * from the token. Not enough stock: 400. Returns 201 with the movement and
	 * the resulting stock.
	 */
	@PostMapping("/inventario/movimientos")
	public ResponseEntity<MovimientoResponse> registrarMovimiento(
			@Valid @RequestBody RegistrarMovimientoRequest request, @AuthenticationPrincipal Jwt jwt) {
		MovimientoResponse movimiento = inventarioService.registrarMovimiento(request, jwt.getSubject());
		return ResponseEntity.status(HttpStatus.CREATED).body(movimiento);
	}

}
