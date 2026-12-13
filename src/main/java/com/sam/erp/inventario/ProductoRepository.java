package com.sam.erp.inventario;

import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductoRepository extends JpaRepository<Producto, Long> {

	Optional<Producto> findByCodigoSku(String codigoSku);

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
