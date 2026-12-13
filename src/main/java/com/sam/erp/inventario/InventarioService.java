package com.sam.erp.inventario;

import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sam.erp.config.RecursoNoEncontradoException;
import com.sam.erp.inventario.dto.ActualizarProductoRequest;
import com.sam.erp.inventario.dto.CrearProductoRequest;
import com.sam.erp.inventario.dto.ProductoResponse;

/**
 * Product catalogue (task 3.2). Stock movements and repurchase reminders are
 * added in task 3.3.
 */
@Service
public class InventarioService {

	private final ProductoRepository productoRepository;

	public InventarioService(ProductoRepository productoRepository) {
		this.productoRepository = productoRepository;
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
