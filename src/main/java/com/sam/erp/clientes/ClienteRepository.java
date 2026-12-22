package com.sam.erp.clientes;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Customer directory. Customers with sales are never deleted (the kardex points to
 * them): they are deactivated. Only a SUPER_USER can delete one with no movements.
 */
public interface ClienteRepository extends JpaRepository<Cliente, Long> {

	Optional<Cliente> findByCodigoCliente(String codigoCliente);

	/** True when any kardex movement points to this customer (then it can never be deleted). */
	@Query("select count(m) > 0 from MovimientoInventario m where m.cliente.id = :clienteId")
	boolean tieneMovimientos(@Param("clienteId") Long clienteId);

	/**
	 * Search by part of the name, phone or code (CLI-0001), any case; in names
	 * accents and the ñ are ignored too ("sofia" finds "Sofía"). When the
	 * text looks like a phone number, the phone is also compared by its digits
	 * only, so "98765432", "9876 5432" and "+504 98765432" all find
	 * "+504 9876-5432".
	 *
	 * @param patron           an already-escaped LIKE pattern in lower case, e.g. "%juan%"; null for all
	 * @param patronNombre     the same pattern without accents, for the name; null for all
	 * @param patronDigitos    "%98765432%" (digits only), or null when the text is not a phone number
	 * @param incluirInactivos also return deactivated customers
	 */
	@Query("""
			select c from Cliente c
			where (:patron is null
			       or cast(function('translate', lower(c.nombre), 'áéíóúüñ', 'aeiouun') as String)
			           like :patronNombre escape '\\'
			       or lower(c.codigoCliente) like :patron escape '\\'
			       or lower(coalesce(c.telefono, '')) like :patron escape '\\'
			       or (:patronDigitos is not null
			           and cast(function('regexp_replace', coalesce(c.telefono, ''), '[^0-9]', '', 'g') as String)
			               like :patronDigitos))
			  and (:incluirInactivos = true or c.activo = true)
			order by c.nombre, c.id
			""")
	List<Cliente> buscar(@Param("patron") String patron, @Param("patronNombre") String patronNombre,
			@Param("patronDigitos") String patronDigitos,
			@Param("incluirInactivos") boolean incluirInactivos);

}
