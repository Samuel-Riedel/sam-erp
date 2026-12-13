package com.sam.erp.inventario;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductoRepository extends JpaRepository<Producto, Long> {

	Optional<Producto> findByCodigoSku(String codigoSku);

	/**
	 * Product search for the catalogue screen, sorted by name.
	 *
	 * @param patron           lowercase LIKE pattern matched against name and SKU,
	 *                         with %, _ and \ already escaped ("%" matches everything)
	 * @param soloStockBajo    only products at or below their minimum stock
	 * @param incluirInactivos also return deactivated products
	 */
	@Query("""
			select p from Producto p
			where (lower(p.nombre) like :patron escape '\\' or lower(p.codigoSku) like :patron escape '\\')
			  and (:soloStockBajo = false or p.stockActual <= p.stockMinimo)
			  and (:incluirInactivos = true or p.activo = true)
			order by p.nombre, p.id
			""")
	List<Producto> buscar(@Param("patron") String patron, @Param("soloStockBajo") boolean soloStockBajo,
			@Param("incluirInactivos") boolean incluirInactivos);

	/**
	 * Reads a product and locks its row ({@code SELECT ... FOR UPDATE}) until the
	 * current transaction ends. Use it before changing stock: if two phones sell
	 * the same product at the same moment, the second waits for the first to
	 * finish and then sees the updated stock, so stock can never be oversold.
	 * Must be called inside a transaction.
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select p from Producto p where p.id = :id")
	Optional<Producto> findByIdForUpdate(@Param("id") Long id);

}
