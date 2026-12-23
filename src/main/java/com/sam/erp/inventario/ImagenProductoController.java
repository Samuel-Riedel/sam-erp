package com.sam.erp.inventario;

import java.util.Base64;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.sam.erp.config.RecursoNoEncontradoException;
import com.sam.erp.config.SolicitudInvalidaException;

/**
 * The photo of a product, sent and received as a "data:image/jpeg;base64,..." text,
 * so it travels with the login token and the strict content security policy.
 * Everyone sees it; ADMIN changes it (like the rest of the product).
 */
@RestController
@RequestMapping("/api/productos/{id}/imagen")
public class ImagenProductoController {

	private static final String PREFIJO = "data:image/jpeg;base64,";
	private static final int MAXIMO_BYTES = 200 * 1024;

	public record Imagen(@NotBlank @Size(max = 300_000) String datos) {
	}

	private final JdbcTemplate jdbc;

	public ImagenProductoController(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	@GetMapping
	public Imagen ver(@PathVariable Long id) {
		List<byte[]> filas = jdbc.query("SELECT datos FROM producto_imagenes WHERE producto_id = ?",
				(rs, n) -> rs.getBytes(1), id);
		if (filas.isEmpty()) {
			throw new RecursoNoEncontradoException("Este producto no tiene foto.");
		}
		return new Imagen(PREFIJO + Base64.getEncoder().encodeToString(filas.getFirst()));
	}

	@PutMapping
	@PreAuthorize("hasRole('ADMIN')")
	@Transactional
	public ResponseEntity<Void> guardar(@PathVariable Long id, @Valid @RequestBody Imagen imagen) {
		byte[] bytes = decodificar(imagen.datos());
		marcarCambio(id, "imagen_version + 1");
		jdbc.update("""
				INSERT INTO producto_imagenes (producto_id, datos) VALUES (?, ?)
				ON CONFLICT (producto_id) DO UPDATE SET datos = EXCLUDED.datos
				""", id, bytes);
		return ResponseEntity.noContent().build();
	}

	@DeleteMapping
	@PreAuthorize("hasRole('ADMIN')")
	@Transactional
	public ResponseEntity<Void> quitar(@PathVariable Long id) {
		marcarCambio(id, "0");
		jdbc.update("DELETE FROM producto_imagenes WHERE producto_id = ?", id);
		return ResponseEntity.noContent().build();
	}

	/** {@code valor} is a constant of this class, never user input. */
	private void marcarCambio(Long id, String valor) {
		if (jdbc.update("UPDATE productos SET imagen_version = " + valor + " WHERE id = ?", id) == 0) {
			throw new RecursoNoEncontradoException("No existe el producto con id " + id + ".");
		}
	}

	private static byte[] decodificar(String datos) {
		if (datos.startsWith(PREFIJO)) {
			try {
				byte[] bytes = Base64.getDecoder().decode(datos.substring(PREFIJO.length()));
				boolean jpeg = bytes.length > 3 && bytes[0] == (byte) 0xFF && bytes[1] == (byte) 0xD8;
				if (jpeg && bytes.length <= MAXIMO_BYTES) {
					return bytes;
				}
			} catch (IllegalArgumentException notBase64) {
				// reported below
			}
		}
		throw new SolicitudInvalidaException("La foto debe ser una imagen JPEG de 200 KB como máximo.");
	}

}
