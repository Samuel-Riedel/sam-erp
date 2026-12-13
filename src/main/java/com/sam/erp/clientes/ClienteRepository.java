package com.sam.erp.clientes;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Customer directory. There is no delete: customers are deactivated instead. */
public interface ClienteRepository extends JpaRepository<Cliente, Long> {

	Optional<Cliente> findByCodigoCliente(String codigoCliente);

	/**
	 * Search by part of the name, phone or code (CLI-0001), any case.
	 *
	 * @param patron           an already-escaped LIKE pattern in lower case, e.g. "%juan%"; null for all
	 * @param incluirInactivos also return deactivated customers
	 */
	@Query("""
			select c from Cliente c
			where (:patron is null
			       or lower(c.nombre) like :patron escape '\\'
			       or lower(c.codigoCliente) like :patron escape '\\'
			       or lower(coalesce(c.telefono, '')) like :patron escape '\\')
			  and (:incluirInactivos = true or c.activo = true)
			order by c.nombre, c.id
			""")
	List<Cliente> buscar(@Param("patron") String patron, @Param("incluirInactivos") boolean incluirInactivos);

}
