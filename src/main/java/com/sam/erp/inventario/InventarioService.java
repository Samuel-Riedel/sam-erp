package com.sam.erp.inventario;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sam.erp.clientes.Cliente;
import com.sam.erp.clientes.ClienteRepository;
import com.sam.erp.clientes.dto.CrearClienteRequest;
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
import com.sam.erp.inventario.dto.RegistrarPedidoRequest;
import com.sam.erp.inventario.dto.ResumenVentasResponse;
import com.sam.erp.inventario.dto.ResumenVentasResponse.ClienteVentas;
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

	@Autowired
	private CategoriaRepository categoriaRepository;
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

	/**
	 * Kardex history, newest first. {@code productoId} null means every product;
	 * {@code clienteId} gives one customer's history (their purchases).
	 */
	@Transactional(readOnly = true)
	public PaginaResponse<KardexItemResponse> listarKardex(Long productoId, Long clienteId, int pagina, int tamano) {
		return PaginaResponse.of(consultas.kardex(productoId, clienteId, pagina, tamano), pagina, tamano,
				consultas.contarKardex(productoId, clienteId));
	}

	/** Sales of a period; without dates, the current Honduras month up to today. */
	@Transactional(readOnly = true)
	public ResumenVentasResponse resumenVentas(LocalDate desde, LocalDate hasta) {
		LocalDate fin = hasta != null ? hasta : LocalDate.now(clock);
		LocalDate inicio = desde != null ? desde : fin.withDayOfMonth(1);
		if (inicio.isAfter(fin)) {
			throw new SolicitudInvalidaException("La fecha inicial no puede ser posterior a la final.");
		}
		List<ClienteVentas> filas = consultas.ventasPorCliente(inicio, fin);
		long total = filas.stream().mapToLong(ClienteVentas::ventas).sum();
		long sinCliente = filas.stream().filter(f -> f.clienteId() == null).mapToLong(ClienteVentas::ventas).sum();
		return new ResumenVentasResponse(inicio, fin, total, sinCliente,
				filas.stream().filter(f -> f.clienteId() != null).toList());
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
		Usuario usuario = cargarUsuario(username);
		Producto producto = bloquearProducto(request.productoId());
		Cliente cliente = clienteDeLaVenta(request.tipoMovimiento(), request.clienteId(), request.clienteNuevo());
		return aplicar(producto, cliente, usuario, request.tipoMovimiento(), request.cantidad(),
				limpiar(request.motivo()));
	}

	/**
	 * Records several products at once (a sale of many products to one customer,
	 * or a whole delivery) in ONE all-or-nothing transaction. Every line goes
	 * through exactly the same steps as {@link #registrarMovimiento}: its own
	 * kardex movement, its own stock check and, on a sale to a customer, its own
	 * repurchase reminder. If one line fails (e.g. not enough stock of one
	 * product), nothing at all is saved and the error names that product.
	 * <p>
	 * The product rows are locked in id order, whatever order the lines come in:
	 * if two phones send orders with the same products at the same moment, both
	 * ask for the locks in the same order, so one simply waits for the other and
	 * they can never block each other forever (a deadlock).
	 *
	 * @return one movement per line, in the order the lines were sent
	 */
	@Transactional
	public List<MovimientoResponse> registrarPedido(RegistrarPedidoRequest request, String username) {
		List<Long> ids = request.lineas().stream().map(RegistrarPedidoRequest.Linea::productoId).toList();
		if (new HashSet<>(ids).size() != ids.size()) {
			throw new SolicitudInvalidaException(
					"Un producto aparece dos veces en el pedido: ponga toda su cantidad en una sola línea.");
		}

		Usuario usuario = cargarUsuario(username);
		Map<Long, Producto> productos = new HashMap<>();
		ids.stream().sorted().forEach(id -> productos.put(id, bloquearProducto(id)));
		Cliente cliente = clienteDeLaVenta(request.tipoMovimiento(), request.clienteId(), request.clienteNuevo());
		String motivo = limpiar(request.motivo());

		return request.lineas().stream()
				.map(linea -> aplicar(productos.get(linea.productoId()), cliente, usuario,
						request.tipoMovimiento(), linea.cantidad(), motivo))
				.toList();
	}

	/**
	 * Changes the stock of an already locked product and writes the kardex line
	 * (steps 2 to 4 of {@link #registrarMovimiento}).
	 */
	private MovimientoResponse aplicar(Producto producto, Cliente cliente, Usuario usuario, TipoMovimiento tipo,
			int cantidad, String motivo) {
		LocalDate fechaProximaRecompra = null;
		switch (tipo) {
			case ENTRADA -> producto.sumarStock(cantidad);
			case SALIDA -> {
				producto.restarStock(cantidad); // throws InsufficientStockException -> 400
				if (cliente != null) {
					movimientoRepository.cerrarAlertasPendientes(cliente.getId(), producto.getId());
					fechaProximaRecompra = LocalDate.now(clock).plusDays(cliente.getFrecuenciaRecompraDias());
				}
			}
		}

		MovimientoInventario movimiento = movimientoRepository.saveAndFlush(new MovimientoInventario(
				producto, cliente, usuario, tipo, cantidad, motivo, fechaProximaRecompra));
		return MovimientoResponse.from(movimiento);
	}

	private Usuario cargarUsuario(String username) {
		return usuarioRepository.findByUsername(username)
				.orElseThrow(() -> new RecursoNoEncontradoException("No existe el usuario " + username + "."));
	}

	/** Reads and locks (FOR UPDATE) an active product. */
	private Producto bloquearProducto(Long productoId) {
		Producto producto = productoRepository.findByIdForUpdate(productoId)
				.orElseThrow(() -> new RecursoNoEncontradoException(
						"No existe el producto con id " + productoId + "."));
		if (!producto.isActivo()) {
			throw new SolicitudInvalidaException(
					"El producto " + producto.getCodigoSku() + " está desactivado: no admite movimientos.");
		}
		return producto;
	}

	/**
	 * The customer of a movement. A new one is saved inside the caller's
	 * transaction: if the sale fails, the customer is not created either.
	 */
	private Cliente clienteDeLaVenta(TipoMovimiento tipo, Long clienteId, CrearClienteRequest nuevo) {
		if (nuevo == null) {
			return cargarCliente(clienteId);
		}
		if (tipo != TipoMovimiento.SALIDA || clienteId != null) {
			throw new SolicitudInvalidaException(
					"Un cliente nuevo solo se puede crear en una venta sin otro cliente elegido.");
		}
		return clienteRepository.saveAndFlush(new Cliente(nuevo.nombre().strip(), limpiar(nuevo.telefono()),
				nuevo.tipoCliente(), nuevo.frecuenciaRecompraDias(), limpiar(nuevo.direccion()), limpiar(nuevo.notas())));
	}

	/** The active customer with this id, or null when no customer was given. */
	private Cliente cargarCliente(Long clienteId) {
		if (clienteId == null) {
			return null;
		}
		Cliente cliente = clienteRepository.findById(clienteId)
				.orElseThrow(() -> new RecursoNoEncontradoException(
						"No existe el cliente con id " + clienteId + "."));
		if (!cliente.isActivo()) {
			throw new SolicitudInvalidaException(
					"El cliente " + cliente.getCodigoCliente() + " está desactivado.");
		}
		return cliente;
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

	/**
	 * Creates a product with stock 0. With an initial stock, the same transaction
	 * adds it as an ordinary ENTRADA signed by the user (rule 3): product and
	 * kardex line are saved together or not at all.
	 */
	@Transactional
	public ProductoResponse crearProducto(CrearProductoRequest request, String username) {
		Producto producto = new Producto(request.nombre().strip(), limpiar(request.presentacion()),
				request.stockMinimo());
		producto.setCategoria(cargarCategoria(request.categoriaId()));
		productoRepository.saveAndFlush(producto);
		if (request.stockInicial() != null && request.stockInicial() > 0) {
			// The new row is invisible to other transactions until commit: no lock needed.
			aplicar(producto, null, cargarUsuario(username), TipoMovimiento.ENTRADA, request.stockInicial(),
					"Stock inicial");
		}
		return ProductoResponse.from(producto);
	}

	@Transactional
	public ProductoResponse actualizarProducto(Long id, ActualizarProductoRequest request) {
		Producto producto = cargar(id);
		producto.setNombre(request.nombre().strip());
		producto.setPresentacion(limpiar(request.presentacion()));
		producto.setStockMinimo(request.stockMinimo());
		producto.setActivo(request.activo());
		// no category sent = keep the one it has: a product never goes back to "none"
		if (request.categoriaId() != null) {
			producto.setCategoria(cargarCategoria(request.categoriaId()));
		}
		productoRepository.flush(); // the database may assign the code now
		return ProductoResponse.from(producto);
	}

	private Categoria cargarCategoria(Long id) {
		if (id == null) {
			return null;
		}
		return categoriaRepository.findById(id)
				.orElseThrow(() -> new RecursoNoEncontradoException("No existe la categoría con id " + id + "."));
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
