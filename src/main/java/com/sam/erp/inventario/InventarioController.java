package com.sam.erp.inventario;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.sam.erp.inventario.dto.ActualizarProductoRequest;
import com.sam.erp.inventario.dto.CrearProductoRequest;
import com.sam.erp.inventario.dto.KardexItemResponse;
import com.sam.erp.inventario.dto.MovimientoResponse;
import com.sam.erp.inventario.dto.PaginaResponse;
import com.sam.erp.inventario.dto.ProductoResponse;
import com.sam.erp.inventario.dto.RecompraPendienteResponse;
import com.sam.erp.inventario.dto.RegistrarMovimientoRequest;
import com.sam.erp.inventario.dto.RegistrarPedidoRequest;
import com.sam.erp.inventario.dto.ResumenVentasResponse;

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

	/** Creates a product (optionally with its initial stock): 201 + Location. */
	@PostMapping("/productos")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<ProductoResponse> crear(@Valid @RequestBody CrearProductoRequest request,
			@AuthenticationPrincipal Jwt jwt) {
		ProductoResponse creado = inventarioService.crearProducto(request, jwt.getSubject());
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

	/**
	 * Several products at once (every logged-in role): a sale of many products
	 * to one customer, or a whole delivery. All lines are saved together or none
	 * is (e.g. 400 if one product has not enough stock). Returns 201 with one
	 * movement per line.
	 */
	@PostMapping("/inventario/pedidos")
	public ResponseEntity<List<MovimientoResponse>> registrarPedido(
			@Valid @RequestBody RegistrarPedidoRequest request, @AuthenticationPrincipal Jwt jwt) {
		List<MovimientoResponse> movimientos = inventarioService.registrarPedido(request, jwt.getSubject());
		return ResponseEntity.status(HttpStatus.CREATED).body(movimientos);
	}

	/**
	 * Kardex history, newest first: GET /api/inventario/movimientos?pagina=0&tamano=20&productoId=3
	 * A customer's purchase history: GET /api/inventario/movimientos?clienteId=5
	 *
	 * @param productoId only this product's movements (optional)
	 * @param clienteId  only this customer's movements (optional)
	 * @param pagina     page number, from 0
	 * @param tamano     rows per page, 1 to 100
	 */
	@GetMapping("/inventario/movimientos")
	public PaginaResponse<KardexItemResponse> kardex(
			@RequestParam(required = false) Long productoId,
			@RequestParam(required = false) Long clienteId,
			@RequestParam(defaultValue = "0") @Min(0) int pagina,
			@RequestParam(defaultValue = "20") @Min(1) @Max(100) int tamano) {
		return inventarioService.listarKardex(productoId, clienteId, pagina, tamano);
	}

	/**
	 * Sales of a period: GET /api/inventario/ventas/resumen?desde=2026-12-01&hasta=2026-12-30
	 * Both days included; without dates, the current month up to today.
	 */
	@GetMapping("/inventario/ventas/resumen")
	public ResumenVentasResponse resumenVentas(
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
		return inventarioService.resumenVentas(desde, hasta);
	}

	/** "Clientes por contactar": overdue repurchases and those due in the next days, most urgent first. */
	@GetMapping("/inventario/recompras-pendientes")
	public List<RecompraPendienteResponse> recomprasPendientes() {
		return inventarioService.recomprasPendientes();
	}

	/** "Marcar como contactado". 204 on success, also if it was already closed. */
	@PatchMapping("/inventario/recompras/{movimientoId}/atender")
	public ResponseEntity<Void> atenderRecompra(@PathVariable Long movimientoId) {
		inventarioService.atenderRecompra(movimientoId);
		return ResponseEntity.noContent().build();
	}

}
