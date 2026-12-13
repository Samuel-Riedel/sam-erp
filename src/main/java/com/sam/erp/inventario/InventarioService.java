package com.sam.erp.inventario;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sam.erp.clientes.Cliente;
import com.sam.erp.clientes.ClienteRepository;
import com.sam.erp.config.RecursoNoEncontradoException;
import com.sam.erp.config.SolicitudInvalidaException;
import com.sam.erp.inventario.dto.ActualizarProductoRequest;
import com.sam.erp.inventario.dto.CrearProductoRequest;
import com.sam.erp.inventario.dto.KardexItemResponse;
import com.sam.erp.inventario.dto.MovimientoResponse;
import com.sam.erp.inventario.dto.PaginaResponse;
import com.sam.erp.inventario.dto.ProductoResponse;
import com.sam.erp.inventario.dto.RecompraPendienteResponse;
import com.sam.erp.inventario.dto.RegistrarMovimientoRequest;
import com.sam.erp.usuarios.Usuario;
import com.sam.erp.usuarios.UsuarioRepository;

/**
 * Product catalogue and stock movements: the core of business rules 2, 3 and 4.
 */
@Service
public class InventarioService {

	private final ProductoRepository productoRepository;
	private final MovimientoRepository movimientoRepository;
	private final UsuarioRepository usuarioRepository;
	private final ClienteRepository clienteRepository;
	private final InventarioConsultas consultas;
	private final Clock clock;
	private final int diasAnticipacionRecompra;

	public InventarioService(ProductoRepository productoRepository, MovimientoRepository movimientoRepository,
			UsuarioRepository usuarioRepository, ClienteRepository clienteRepository, InventarioConsultas consultas,
			Clock clock,
			@Value("${sam.recompras.dias-anticipacion:5}") int diasAnticipacionRecompra) {
		this.productoRepository = productoRepository;
		this.movimientoRepository = movimientoRepository;
		this.usuarioRepository = usuarioRepository;
		this.clienteRepository = clienteRepository;
		this.consultas = consultas;
		this.clock = clock;
		this.diasAnticipacionRecompra = diasAnticipacionRecompra;
	}

	/** Kardex history, newest first. {@code productoId} null means every product. */
	@Transactional(readOnly = true)
	public PaginaResponse<KardexItemResponse> listarKardex(Long productoId, int pagina, int tamano) {
		return PaginaResponse.of(consultas.kardex(productoId, pagina, tamano), pagina, tamano,
				consultas.contarKardex(productoId));
	}

	/**
	 * "Clientes por contactar": open reminders that are overdue or due within the
	 * next {@code sam.recompras.dias-anticipacion} days (5 by default), counted on
	 * Honduras dates, most urgent first.
	 */
	@Transactional(readOnly = true)
	public List<RecompraPendienteResponse> recomprasPendientes() {
		LocalDate hoy = LocalDate.now(clock);
		return consultas.recomprasPendientes(hoy.plusDays(diasAnticipacionRecompra)).stream()
				.map(fila -> {
					long diasRestantes = ChronoUnit.DAYS.between(hoy, fila.fechaProximaRecompra());
					RecompraPendienteResponse.Estado estado = diasRestantes < 0 ? RecompraPendienteResponse.Estado.VENCIDA
							: diasRestantes == 0 ? RecompraPendienteResponse.Estado.HOY
									: RecompraPendienteResponse.Estado.PROXIMA;
					return new RecompraPendienteResponse(fila.movimientoId(), fila.clienteId(), fila.codigoCliente(),
							fila.cliente(), fila.telefono(), fila.tipoCliente(), fila.productoId(), fila.codigoSku(),
							fila.producto(), fila.presentacion(), fila.cantidad(), fila.fechaCompra(),
							fila.fechaProximaRecompra(), ChronoUnit.DAYS.between(fila.fechaCompra(), hoy),
							diasRestantes, estado);
				})
				.toList();
	}

	/**
	 * "Marcar como contactado": closes one repurchase reminder. Calling it again on
	 * a closed reminder does nothing. Only alerta_recompra_atendida changes; the
	 * kardex line itself stays as it was.
	 */
	@Transactional
	public void atenderRecompra(Long movimientoId) {
		MovimientoInventario movimiento = movimientoRepository.findById(movimientoId)
				.orElseThrow(() -> new RecursoNoEncontradoException(
						"No existe el movimiento con id " + movimientoId + "."));
		if (movimiento.getFechaProximaRecompra() == null) {
			throw new SolicitudInvalidaException(
					"El movimiento " + movimientoId + " no tiene recordatorio de recompra.");
		}
		movimiento.marcarAlertaAtendida();
	}

	/**
	 * Records a stock entry or exit as one all-or-nothing transaction:
	 * <ol>
	 * <li>locks the product row (SELECT ... FOR UPDATE), so two simultaneous
	 * sales of the same product run one after the other, never interleaved;</li>
	 * <li>checks the stock and updates it (a SALIDA can never leave it negative);</li>
	 * <li>on a SALIDA to a customer, closes that customer's open reminders for this
	 * product and sets the next repurchase date = today in Honduras + the
	 * customer's cycle in days;</li>
	 * <li>writes the movement to the kardex, signed by the logged-in user.</li>
	 * </ol>
	 * If any step fails, nothing is saved.
	 *
	 * @param username the logged-in user (from the token, never from the request body)
	 */
	@Transactional
	public MovimientoResponse registrarMovimiento(RegistrarMovimientoRequest request, String username) {
		Usuario usuario = usuarioRepository.findByUsername(username)
				.orElseThrow(() -> new RecursoNoEncontradoException("No existe el usuario " + username + "."));

		Producto producto = productoRepository.findByIdForUpdate(request.productoId())
				.orElseThrow(() -> new RecursoNoEncontradoException(
						"No existe el producto con id " + request.productoId() + "."));
		if (!producto.isActivo()) {
			throw new SolicitudInvalidaException(
					"El producto " + producto.getCodigoSku() + " está desactivado: no admite movimientos.");
		}

		Cliente cliente = null;
		if (request.clienteId() != null) {
			cliente = clienteRepository.findById(request.clienteId())
					.orElseThrow(() -> new RecursoNoEncontradoException(
							"No existe el cliente con id " + request.clienteId() + "."));
			if (!cliente.isActivo()) {
				throw new SolicitudInvalidaException(
						"El cliente " + cliente.getCodigoCliente() + " está desactivado.");
			}
		}

		LocalDate fechaProximaRecompra = null;
		switch (request.tipoMovimiento()) {
			case ENTRADA -> producto.sumarStock(request.cantidad());
			case SALIDA -> {
				producto.restarStock(request.cantidad()); // throws InsufficientStockException -> 400
				if (cliente != null) {
					movimientoRepository.cerrarAlertasPendientes(cliente.getId(), producto.getId());
					fechaProximaRecompra = LocalDate.now(clock).plusDays(cliente.getFrecuenciaRecompraDias());
				}
			}
		}

		MovimientoInventario movimiento = movimientoRepository.saveAndFlush(new MovimientoInventario(
				producto, cliente, usuario, request.tipoMovimiento(), request.cantidad(),
				limpiar(request.motivo()), fechaProximaRecompra));
		return MovimientoResponse.from(movimiento);
	}

	/**
	 * @param texto            part of the name or SKU, any case; empty or null for all
	 * @param soloStockBajo    only products at or below their minimum stock
	 * @param incluirInactivos also show deactivated products
	 */
	@Transactional(readOnly = true)
	public List<ProductoResponse> buscarProductos(String texto, boolean soloStockBajo, boolean incluirInactivos) {
		return productoRepository.buscar(patronLike(texto), soloStockBajo, incluirInactivos).stream()
				.map(ProductoResponse::from)
				.toList();
	}

	@Transactional(readOnly = true)
	public ProductoResponse obtenerProducto(Long id) {
		return ProductoResponse.from(cargar(id));
	}

	@Transactional
	public ProductoResponse crearProducto(CrearProductoRequest request) {
		Producto producto = new Producto(request.nombre().strip(), limpiar(request.presentacion()),
				request.stockMinimo());
		return ProductoResponse.from(productoRepository.saveAndFlush(producto));
	}

	@Transactional
	public ProductoResponse actualizarProducto(Long id, ActualizarProductoRequest request) {
		Producto producto = cargar(id);
		producto.setNombre(request.nombre().strip());
		producto.setPresentacion(limpiar(request.presentacion()));
		producto.setStockMinimo(request.stockMinimo());
		producto.setActivo(request.activo());
		return ProductoResponse.from(producto);
	}

	private Producto cargar(Long id) {
		return productoRepository.findById(id)
				.orElseThrow(() -> new RecursoNoEncontradoException("No existe el producto con id " + id + "."));
	}

	/** "Jabón" becomes "%jabón%"; %, _ and \ typed by the user are matched literally. */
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

	private static String limpiar(String texto) {
		return texto == null || texto.isBlank() ? null : texto.strip();
	}

}
