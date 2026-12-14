/**
 * Usuarios: the accounts that can log in to SAM (ADMIN and SUPER_USER only).
 * List, create, activate/deactivate and reset a forgotten password.
 *
 * Same rules as the server (UsuarioService), so buttons that would only get a
 * "not allowed" answer are not shown: an ADMIN manages USER accounts only, a
 * SUPER_USER any account, and nobody deactivates or resets their own account
 * here (their own password is changed with "Cambiar contraseña"). The server
 * checks every rule again anyway.
 */

import { api } from './api.js';
import { avisar, el } from './dom.js';
import { fechaCorta } from './honduras.js';

export const ROLES = {
	USER: { nombre: 'Operador', detalle: 'Registra entradas, salidas y clientes.' },
	ADMIN: { nombre: 'Administrador', detalle: 'Además crea y gestiona cuentas de operadores.' },
	SUPER_USER: { nombre: 'Técnico', detalle: 'Control total del sistema.' },
};

const PATRON_USERNAME = /^[a-z0-9._-]{3,50}$/;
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
	if (gestionable) {
		const restablecer = el('button', { type: 'button', class: `${CLASE_BOTON_SECUNDARIO} text-marca-700 ring-marca-600` },
			'Restablecer contraseña');
		restablecer.addEventListener('click', () => abrirRestablecer(cuenta));
		const estado = el('button', {
			type: 'button',
			class: `${CLASE_BOTON_SECUNDARIO} ${cuenta.activo ? 'text-red-700 ring-red-300' : 'text-marca-700 ring-marca-600'}`,
		}, cuenta.activo ? 'Desactivar' : 'Activar');
		estado.addEventListener('click', () => cambiarEstado(cuenta, recargar));
		acciones = el('div', 'mt-3 flex flex-wrap gap-2', restablecer, estado);
	} else if (esPropia) {
		acciones = el('p', 'mt-3 text-xs text-slate-500', 'Es su cuenta. Su contraseña se cambia en «Cambiar contraseña».');
	}

	return el('li', `rounded-2xl bg-white p-4 shadow-sm ring-1 ring-slate-200 ${cuenta.activo ? '' : 'opacity-70'}`,
		el('div', 'flex items-start justify-between gap-3',
			el('div', 'min-w-0',
				el('p', 'font-semibold text-slate-900', cuenta.nombre),
				el('p', 'mt-0.5 flex flex-wrap items-center gap-1.5 text-xs text-slate-500',
					el('span', 'font-medium text-slate-700', cuenta.username),
					el('span', 'rounded-full bg-slate-100 px-2 py-0.5 text-slate-700', rol.nombre),
					esPropia && el('span', 'rounded-full bg-marca-50 px-2 py-0.5 text-marca-800 ring-1 ring-marca-100', 'Usted'),
					!cuenta.activo && el('span', 'rounded-full bg-red-50 px-2 py-0.5 text-red-700 ring-1 ring-red-200', 'Inactiva')))),
		el('p', 'mt-2 text-xs text-slate-400', `${rol.detalle} Creada el ${fechaCorta(cuenta.creadoEn.slice(0, 10))}.`),
		acciones);
}

// --- activate / deactivate ----------------------------------------------------

async function cambiarEstado(cuenta, recargar) {
	if (cuenta.activo) {
		const seguro = await confirmar(`¿Desactivar la cuenta de ${cuenta.nombre}?`,
			'No podrá entrar a SAM hasta que alguien la active de nuevo. Su historial se conserva.',
			'Sí, desactivar');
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

/** Small in-page yes/no window (never the browser's confirm()). Resolves true on "yes". */
function confirmar(titulo, texto, textoSi) {
	return new Promise((resolver) => {
		const si = el('button', {
			type: 'button', class: 'rounded-lg bg-red-700 px-4 py-2.5 text-sm font-semibold text-white hover:bg-red-800',
		}, textoSi);
		const no = el('button', {
			type: 'button', class: 'rounded-lg px-4 py-2.5 text-sm font-medium text-slate-600 hover:bg-slate-100',
		}, 'Cancelar');
		const dialogo = ventana(titulo, el('div', 'space-y-4 p-5',
			el('h2', 'text-lg font-semibold text-slate-900', titulo),
			el('p', 'text-sm text-slate-600', texto),
			el('div', 'flex justify-end gap-2', no, si)));
		let respuesta = false;
		si.addEventListener('click', () => { respuesta = true; dialogo.close(); });
		no.addEventListener('click', () => dialogo.close());
		dialogo.addEventListener('close', () => resolver(respuesta));
		no.focus();
	});
}

// --- new account --------------------------------------------------------------

function abrirNuevaCuenta(actual, alTerminar) {
	const nombre = el('input', { id: 'usr-nombre', type: 'text', maxlength: 100, autocomplete: 'off', class: CLASE_CAMPO });
	const username = el('input', {
		id: 'usr-username', type: 'text', maxlength: 50, autocomplete: 'off', autocapitalize: 'none', spellcheck: false,
		class: CLASE_CAMPO, placeholder: 'maria',
	});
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
		'La persona entra con este usuario y contraseña. Dígale la contraseña en persona, no por mensaje.',
		'Crear cuenta', [
			campo('usr-nombre', 'Nombre', nombre),
			campo('usr-username', 'Usuario para entrar', username,
				'De 3 a 50 caracteres: minúsculas, números, punto, guion o guion bajo. No se puede cambiar después.'),
			el('div', null, el('label', { for: 'usr-rol', class: 'block text-sm font-medium text-slate-700' }, 'Rol'), rol, ayudaRol),
			...claves.bloques,
		]);
	const dialogo = ventana('Nueva cuenta', formulario);

	formulario.addEventListener('submit', async (evento) => {
		evento.preventDefault();
		const datos = {
			nombre: nombre.value.trim(),
			username: username.value.trim(),
			password: claves.nueva.value,
			rol: rol.value,
		};
		const problema = validarCuenta(datos, claves.repetir.value);
		if (problema) {
			mostrarError(error, problema.mensaje);
			({ nombre, username, password: claves.nueva, repetir: claves.repetir })[problema.campo]?.focus();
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
	return validarPassword(datos.password, repetir);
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
