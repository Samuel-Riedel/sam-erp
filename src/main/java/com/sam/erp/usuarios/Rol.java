package com.sam.erp.usuarios;

/** Role hierarchy (business rule 6 in CLAUDE.md). Stored as text in usuarios.rol. */
public enum Rol {

	/** Developer / technical admin: full system control. */
	SUPER_USER,

	/** Business owner: manages operations and USER accounts. */
	ADMIN,

	/** Operators: record stock entries, exits and customers. */
	USER

}
