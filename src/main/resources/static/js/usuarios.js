/**
 * Usuarios: the accounts that can log in to SAM (ADMIN and SUPER_USER only).
 * List, create, activate/deactivate, reset a forgotten password and set the
 * optional email each person can log in with instead of their username.
 *
 * Same rules as the server (UsuarioService), so buttons that would only get a
 * "not allowed" answer are not shown: an ADMIN manages USER accounts only, a
 * SUPER_USER any account, and nobody deactivates or resets their own account
 * here (their own password is changed with "Cambiar contraseña"). Anyone here
 * can change their own email. The server checks every rule again anyway.
 */

import { api } from './api.js';
import { avisar, confirmar, el } from './dom.js';
import { fechaCorta } from './honduras.js';

export const ROLES = {
	USER: { nombre: 'Operador', detalle: 'Registra entradas, salidas y clientes.' },
	ADMIN: { nombre: 'Administrador', detalle: 'Además crea y gestiona cuentas de operadores.' },
	SUPER_USER: { nombre: 'Técnico', detalle: 'Control total del sistema.' },
};

const PATRON_USERNAME = /^[a-z0-9._-]{3,50}$/;
/** Same as EmailUsuario.PATRON on the server; checked after trimming and lowercasing. */
const PATRON_EMAIL = /^[a-z0-9._%+-]+@[a-z0-9-]+(\.[a-z0-9-]+)*\.[a-z]{2,}$/;
const EMAIL_MAXIMO = 254;
const PASSWORD_MINIMO = 8;
const PASSWORD_MAXIMO = 72; // the most BCrypt can use, same as the server

const CLASE_CAMPO = 'mt-1 block w-full rounded-lg border border-slate-300 bg-white px-3 py-2.5 text-base focus:border-marca-600 focus:outline-none focus:ring-2 focus:ring-marca-600/30';
const CLASE_BOTON_SECUNDARIO = 'rounded-lg px-3 py-1.5 text-sm font-medium ring-1 hover:bg-slate-50';

/** Which roles {@code rolActor} may create and manage (mirrors UsuarioService). */
export function rolesGestionables(rolActor) {
	if (rolActor === 'SUPER_USER') {
		return ['USER', 'ADMIN', 'SUPER_USER'];
	}
	return rolActor === 'ADMIN' ? ['USER'] : [];
}

/**
 * @param {HTMLElement} contenedor
 * @param {{username: string, rol: string}} actual the logged-in account
 */
export function pintarUsuarios(contenedor, actual) {
	const nueva = el('button', {
		type: 'button',
		class: 'rounded-lg bg-marca-700 px-4 py-2.5 text-sm font-semibold text-white hover:bg-marca-800',
	}, '+ Nueva cuenta');
	const lista = el('div', 'mt-4', el('p', 'text-sm text-slate-500', 'Cargando…'));

	contenedor.append(
		el('div', 'flex flex-col gap-3 sm:flex-row sm:items-center',
			el('p', 'text-sm text-slate-600', actual.rol === 'ADMIN'
				? 'Cuentas que pueden entrar a SAM. Usted puede crear y gestionar las de los operadores.'
				: 'Cuentas que pueden entrar a SAM.'),
			el('div', 'sm:ml-auto', nueva)),
		lista);

	const cargar = async () => {
		try {
			const cuentas = await api('/api/usuarios');
			pintarLista(lista, cuentas, actual, cargar);
		} catch (error) {
			lista.replaceChildren(el('p', { class: 'rounded-xl bg-red-50 px-4 py-3 text-sm text-red-700', role: 'alert' },
				error.message));
		}
	};

	nueva.addEventListener('click', () => abrirNuevaCuenta(actual, cargar));
	cargar();
}

function pintarLista(lista, cuentas, actual, recargar) {
	const activas = cuentas.filter((c) => c.activo).length;
	lista.replaceChildren(
		el('p', 'mb-3 text-sm text-slate-500',
			`${cuentas.length} ${cuentas.length === 1 ? 'cuenta' : 'cuentas'} · ${activas} ${activas === 1 ? 'activa' : 'activas'}`),
		el('ul', 'grid gap-3 lg:grid-cols-2', ...cuentas.map((c) => tarjetaCuenta(c, actual, recargar))));
}

function tarjetaCuenta(cuenta, actual, recargar) {
	const esPropia = cuenta.username === actual.username;
	const gestionable = !esPropia && rolesGestionables(actual.rol).includes(cuenta.rol);
	const rol = ROLES[cuenta.rol] ?? { nombre: cuenta.rol, detalle: '' };

	let acciones = null;
	if (gestionable || esPropia) {
		const email = el('button', { type: 'button', class: `${CLASE_BOTON_SECUNDARIO} text-marca-700 ring-marca-600` },
			cuenta.email ? 'Cambiar email' : 'Añadir email');
		email.addEventListener('click', () => abrirEmail(cuenta, esPropia, recargar));
		acciones = el('div', 'mt-3 flex flex-wrap gap-2', email);
	}
	if (gestionable) {
		const restablecer = el('button', { type: 'button', class: `${CLASE_BOTON_SECUNDARIO} text-marca-700 ring-marca-600` },
			'Restablecer contraseña');
		restablecer.addEventListener('click', () => abrirRestablecer(cuenta));
		const estado = el('button', {
			type: 'button',
			class: `${CLASE_BOTON_SECUNDARIO} ${cuenta.activo ? 'text-red-700 ring-red-300' : 'text-marca-700 ring-marca-600'}`,
		}, cuenta.activo ? 'Desactivar' : 'Activar');
		estado.addEventListener('click', () => cambiarEstado(cuenta, recargar));
		acciones.append(restablecer, estado);
	} else if (esPropia) {
		acciones = el('div', null, acciones,
			el('p', 'mt-2 text-xs text-slate-500', 'Es su cuenta. Su contraseña se cambia en «Cambiar contraseña».'));
	}

	return el('li', `rounded-2xl bg-white p-4 shadow-sm ring-1 ring-slate-200 ${cuenta.activo ? '' : 'opacity-70'}`,
		el('div', 'flex items-start justify-between gap-3',
			el('div', 'min-w-0',
				el('p', 'font-semibold text-slate-900', cuenta.nombre),
				el('p', 'mt-0.5 flex flex-wrap items-center gap-1.5 text-xs text-slate-500',
					el('span', 'font-medium text-slate-700', cuenta.username),
					el('span', 'rounded-full bg-slate-100 px-2 py-0.5 text-slate-700', rol.nombre),
					esPropia && el('span', 'rounded-full bg-marca-50 px-2 py-0.5 text-marca-800 ring-1 ring-marca-100', 'Usted'),
					!cuenta.activo && el('span', 'rounded-full bg-red-50 px-2 py-0.5 text-red-700 ring-1 ring-red-200', 'Inactiva')),
				cuenta.email && el('p', 'mt-1 break-all text-xs text-slate-500', cuenta.email))),
		el('p', 'mt-2 text-xs text-slate-400', `${rol.detalle} Creada el ${fechaCorta(cuenta.creadoEn.slice(0, 10))}.`),
		acciones);
}

// --- activate / deactivate ----------------------------------------------------

async function cambiarEstado(cuenta, recargar) {
	if (cuenta.activo) {
		const seguro = await confirmar(`¿Desactivar la cuenta de ${cuenta.nombre}?`,
			'No podrá entrar a SAM hasta que alguien la active de nuevo. Su historial se conserva.',
			'Sí, desactivar', { peligro: true });
		if (!seguro) {
			return;
		}
	}
	try {
		await api(`/api/usuarios/${encodeURIComponent(cuenta.id)}/estado`, {
			method: 'PATCH', body: { activo: !cuenta.activo },
		});
		avisar(cuenta.activo ? `Cuenta desactivada: ${cuenta.nombre}.` : `Cuenta activada: ${cuenta.nombre}.`);
		recargar();
	} catch (error) {
		avisar(error.message, 'error');
	}
}

// --- new account --------------------------------------------------------------

function abrirNuevaCuenta(actual, alTerminar) {
	const nombre = el('input', { id: 'usr-nombre', type: 'text', maxlength: 100, autocomplete: 'off', class: CLASE_CAMPO });
	const username = el('input', {
		id: 'usr-username', type: 'text', maxlength: 50, autocomplete: 'off', autocapitalize: 'none', spellcheck: false,
		class: CLASE_CAMPO, placeholder: 'maria',
	});
	const email = campoEmail('usr-email');
	const permitidos = rolesGestionables(actual.rol);
	const rol = el('select', { id: 'usr-rol', class: CLASE_CAMPO },
		...permitidos.map((r) => el('option', { value: r }, `${ROLES[r].nombre} (${r})`)));
	const ayudaRol = el('p', 'mt-1 text-xs text-slate-500', ROLES[permitidos[0]]?.detalle ?? '');
	rol.addEventListener('change', () => { ayudaRol.textContent = ROLES[rol.value]?.detalle ?? ''; });
	const claves = camposPassword('usr');

	// Usernames are lowercase: help while typing instead of only failing later.
	username.addEventListener('input', () => {
		const limpio = username.value.toLowerCase().replace(/\s+/g, '');
		if (limpio !== username.value) {
			username.value = limpio;
		}
	});

	const { formulario, error, guardar } = formularioBase('Nueva cuenta',
		'La persona entra con este usuario (o su email) y la contraseña. Dígale la contraseña en persona, no por mensaje.',
		'Crear cuenta', [
			campo('usr-nombre', 'Nombre', nombre),
			campo('usr-username', 'Usuario para entrar', username,
				'De 3 a 50 caracteres: minúsculas, números, punto, guion o guion bajo. No se puede cambiar después.'),
			campo('usr-email', 'Email (opcional)', email,
				'Para entrar con el email en vez del usuario. Déjelo vacío si la persona no usa email.'),
			el('div', null, el('label', { for: 'usr-rol', class: 'block text-sm font-medium text-slate-700' }, 'Rol'), rol, ayudaRol),
			...claves.bloques,
		]);
	const dialogo = ventana('Nueva cuenta', formulario);

	formulario.addEventListener('submit', async (evento) => {
		evento.preventDefault();
		const datos = {
			nombre: nombre.value.trim(),
			username: username.value.trim(),
			email: email.value.trim().toLowerCase(),
			password: claves.nueva.value,
			rol: rol.value,
		};
		const problema = validarCuenta(datos, claves.repetir.value);
		if (problema) {
			mostrarError(error, problema.mensaje);
			({ nombre, username, email, password: claves.nueva, repetir: claves.repetir })[problema.campo]?.focus();
			return;
		}
		guardar.disabled = true;
		error.hidden = true;
		try {
			const creada = await api('/api/usuarios', { method: 'POST', body: datos });
			dialogo.close();
			avisar(`Cuenta creada: ${creada.nombre} (${creada.username}).`);
			alTerminar();
		} catch (e) {
			mostrarError(error, e.message);
			guardar.disabled = false;
		}
	});
	nombre.focus();
}

// --- email -------------------------------------------------------------------

function abrirEmail(cuenta, esPropia, recargar) {
	const email = campoEmail('eml-email');
	email.value = cuenta.email ?? '';
	const titulo = esPropia ? 'Su email' : `Email de ${cuenta.nombre}`;
	const { formulario, error, guardar } = formularioBase(titulo,
		`${esPropia ? 'Podrá' : 'La persona podrá'} entrar con este email o con su usuario «${cuenta.username}». `
			+ 'Déjelo vacío para quitarlo. La contraseña no cambia.',
		'Guardar', [campo('eml-email', 'Email', email)]);
	const dialogo = ventana(titulo, formulario);

	formulario.addEventListener('submit', async (evento) => {
		evento.preventDefault();
		const nuevo = email.value.trim().toLowerCase();
		const problema = validarEmail(nuevo);
		if (problema) {
			mostrarError(error, problema.mensaje);
			email.focus();
			return;
		}
		guardar.disabled = true;
		error.hidden = true;
		try {
			await api(`/api/usuarios/${encodeURIComponent(cuenta.id)}/email`, {
				method: 'PATCH', body: { email: nuevo },
			});
			dialogo.close();
			avisar(nuevo ? `Email guardado: ${nuevo}.` : `Email quitado. ${cuenta.nombre} entra solo con el usuario.`);
			recargar();
		} catch (e) {
			mostrarError(error, e.message);
			guardar.disabled = false;
		}
	});
	email.focus();
}

// --- reset password -----------------------------------------------------------

function abrirRestablecer(cuenta) {
	const claves = camposPassword('rst');
	const { formulario, error, guardar } = formularioBase(`Restablecer contraseña de ${cuenta.nombre}`,
		'Úselo si la persona olvidó su contraseña o perdió el teléfono. Sus sesiones abiertas se cerrarán al instante.',
		'Restablecer', claves.bloques);
	const dialogo = ventana(`Restablecer contraseña de ${cuenta.nombre}`, formulario);

	formulario.addEventListener('submit', async (evento) => {
		evento.preventDefault();
		const problema = validarPassword(claves.nueva.value, claves.repetir.value);
		if (problema) {
			mostrarError(error, problema.mensaje);
			({ password: claves.nueva, repetir: claves.repetir })[problema.campo]?.focus();
			return;
		}
		guardar.disabled = true;
		error.hidden = true;
		try {
			await api(`/api/usuarios/${encodeURIComponent(cuenta.id)}/password`, {
				method: 'PATCH', body: { passwordNueva: claves.nueva.value },
			});
			dialogo.close();
			avisar(`Contraseña restablecida para ${cuenta.nombre}. Dígasela en persona.`);
		} catch (e) {
			mostrarError(error, e.message);
			guardar.disabled = false;
		}
	});
	claves.nueva.focus();
}

// --- validation (same limits as the server) -----------------------------------

/** Returns {campo, mensaje} for the first problem, or null. */
export function validarCuenta(datos, repetir) {
	if (!datos.nombre) {
		return { campo: 'nombre', mensaje: 'Escriba el nombre de la persona.' };
	}
	if (datos.nombre.length > 100) {
		return { campo: 'nombre', mensaje: 'El nombre puede tener como máximo 100 caracteres.' };
	}
	if (!PATRON_USERNAME.test(datos.username)) {
		return {
			campo: 'username',
			mensaje: 'El usuario debe tener de 3 a 50 caracteres: minúsculas, números, punto, guion o guion bajo.',
		};
	}
	return validarEmail(datos.email) ?? validarPassword(datos.password, repetir);
}

/** Empty is fine (no email). Expects the text already trimmed and lowercased. Returns {campo, mensaje} or null. */
export function validarEmail(email) {
	if (email && (email.length > EMAIL_MAXIMO || !PATRON_EMAIL.test(email))) {
		return { campo: 'email', mensaje: 'Escriba un email válido, por ejemplo nombre@gmail.com, o déjelo vacío.' };
	}
	return null;
}

/** Returns {campo, mensaje} for the first problem, or null. */
export function validarPassword(password, repetir) {
	if (password.length < PASSWORD_MINIMO || password.length > PASSWORD_MAXIMO) {
		return {
			campo: 'password',
			mensaje: `La contraseña debe tener entre ${PASSWORD_MINIMO} y ${PASSWORD_MAXIMO} caracteres.`,
		};
	}
	if (password !== repetir) {
		return { campo: 'repetir', mensaje: 'Las dos contraseñas no coinciden.' };
	}
	return null;
}

// --- small builders -----------------------------------------------------------

function campo(id, etiqueta, control, ayuda) {
	return el('div', null,
		el('label', { for: id, class: 'block text-sm font-medium text-slate-700' }, etiqueta),
		control,
		ayuda && el('p', 'mt-1 text-xs text-slate-500', ayuda));
}

function campoEmail(id) {
	return el('input', {
		id, type: 'email', inputmode: 'email', maxlength: EMAIL_MAXIMO, autocomplete: 'off', autocapitalize: 'none',
		spellcheck: false, class: CLASE_CAMPO, placeholder: 'nombre@gmail.com',
	});
}

/** "Contraseña" + "Repita la contraseña" + "Mostrar" checkbox. */
function camposPassword(prefijo) {
	const nueva = el('input', { id: `${prefijo}-password`, type: 'password', autocomplete: 'new-password', maxlength: 128, class: CLASE_CAMPO });
	const repetir = el('input', { id: `${prefijo}-repetir`, type: 'password', autocomplete: 'new-password', maxlength: 128, class: CLASE_CAMPO });
	const mostrar = el('input', { id: `${prefijo}-mostrar`, type: 'checkbox', class: 'h-4 w-4 accent-marca-700' });
	mostrar.addEventListener('change', () => {
		nueva.type = mostrar.checked ? 'text' : 'password';
		repetir.type = nueva.type;
	});
	return {
		nueva,
		repetir,
		bloques: [
			campo(`${prefijo}-password`, 'Contraseña', nueva,
				`Entre ${PASSWORD_MINIMO} y ${PASSWORD_MAXIMO} caracteres. Mejor una frase fácil de recordar.`),
			campo(`${prefijo}-repetir`, 'Repita la contraseña', repetir),
			el('label', 'flex items-center gap-2 text-sm text-slate-700', mostrar, 'Mostrar contraseña'),
		],
	};
}

function formularioBase(titulo, subtitulo, textoGuardar, campos) {
	const error = el('p', { class: 'rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700', role: 'alert', hidden: true });
	const guardar = el('button', {
		type: 'submit',
		class: 'rounded-lg bg-marca-700 px-4 py-2.5 text-sm font-semibold text-white hover:bg-marca-800 disabled:opacity-50',
	}, textoGuardar);
	const cancelar = el('button', {
		type: 'button', 'data-cancelar': '', class: 'rounded-lg px-4 py-2.5 text-sm font-medium text-slate-600 hover:bg-slate-100',
	}, 'Cancelar');
	const formulario = el('form', { class: 'space-y-4 p-5', novalidate: true },
		el('div', null,
			el('h2', 'text-lg font-semibold text-slate-900', titulo),
			el('p', 'text-sm text-slate-500', subtitulo)),
		...campos,
		error,
		el('div', 'flex justify-end gap-2', cancelar, guardar));
	return { formulario, error, guardar };
}

/** Opens a modal window with {@code contenido}; it removes itself when closed. */
function ventana(etiqueta, contenido) {
	const dialogo = el('dialog', {
		class: 'm-auto max-h-[calc(100dvh-2rem)] w-[calc(100%-2rem)] max-w-md overflow-y-auto rounded-2xl bg-white p-0 shadow-xl backdrop:bg-slate-900/50',
		'aria-label': etiqueta,
	}, contenido);
	contenido.querySelector('[data-cancelar]')?.addEventListener('click', () => dialogo.close());
	dialogo.addEventListener('close', () => dialogo.remove());
	document.body.append(dialogo);
	dialogo.showModal();
	return dialogo;
}

function mostrarError(caja, mensaje) {
	caja.textContent = mensaje;
	caja.hidden = false;
}
