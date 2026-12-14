/**
 * Talks to the SAM REST API and keeps the login session.
 *
 * The session (token + user) is kept in localStorage so the installed app
 * stays logged in between openings, until the token expires (12 h).
 * The server is stateless: logging out only forgets the token here.
 */

const CLAVE_SESION = 'sam.sesion';

/** Fired on window when the server rejects the token (expired, or account deactivated). */
export const EVENTO_SESION_EXPIRADA = 'sam:sesion-expirada';

/** An error answered by the API: {@code status} is the HTTP code, {@code message} the text to show. */
export class ApiError extends Error {
	constructor(status, mensaje) {
		super(mensaje);
		this.status = status;
	}
}

/** The saved session, or null if there is none or its token has expired. */
export function leerSesion() {
	let sesion;
	try {
		sesion = JSON.parse(localStorage.getItem(CLAVE_SESION));
	} catch {
		sesion = null;
	}
	if (!sesion?.token || !sesion.usuario || !(Date.parse(sesion.expiraEn) > Date.now())) {
		localStorage.removeItem(CLAVE_SESION);
		return null;
	}
	return sesion;
}

function guardarSesion(sesion) {
	localStorage.setItem(CLAVE_SESION, JSON.stringify(sesion));
}

export function cerrarSesion() {
	localStorage.removeItem(CLAVE_SESION);
}

/**
 * POST /api/auth/login. Saves and returns the session.
 * Wrong username or password, or inactive account: ApiError 401.
 */
export async function iniciarSesion(username, password) {
	const respuesta = await enviar('/api/auth/login', { method: 'POST', body: { username, password } }, null);
	const sesion = { token: respuesta.token, expiraEn: respuesta.expiraEn, usuario: respuesta.usuario };
	guardarSesion(sesion);
	return sesion;
}

/**
 * PATCH /api/auth/password. The server closes every older session and returns
 * a fresh token, which replaces the saved one. Wrong current password: ApiError 400.
 */
export async function cambiarPassword(passwordActual, passwordNueva) {
	const respuesta = await api('/api/auth/password', { method: 'PATCH', body: { passwordActual, passwordNueva } });
	const sesion = { token: respuesta.token, expiraEn: respuesta.expiraEn, usuario: respuesta.usuario };
	guardarSesion(sesion);
	return sesion;
}

/**
 * GET /api/auth/me: the account as it is now in the database (its role may
 * have changed since login). Updates the saved session.
 */
export async function refrescarUsuario() {
	const usuario = await api('/api/auth/me');
	const sesion = leerSesion();
	if (sesion) {
		guardarSesion({ ...sesion, usuario });
	}
	return usuario;
}

/**
 * Calls the API with the session token. Returns the parsed JSON (or null for
 * 204). A 401 clears the session and fires EVENTO_SESION_EXPIRADA.
 *
 * @param {string} ruta e.g. "/api/productos?q=cloro"
 * @param {{method?: string, body?: unknown}} opciones
 */
export function api(ruta, opciones = {}) {
	return enviar(ruta, opciones, leerSesion()?.token ?? null);
}

async function enviar(ruta, { method = 'GET', body } = {}, token) {
	const headers = { Accept: 'application/json' };
	if (body !== undefined) {
		headers['Content-Type'] = 'application/json';
	}
	if (token) {
		headers.Authorization = `Bearer ${token}`;
	}

	let respuesta;
	try {
		respuesta = await fetch(ruta, {
			method,
			headers,
			body: body === undefined ? undefined : JSON.stringify(body),
		});
	} catch {
		throw new ApiError(0, 'No hay conexión con el servidor. Revise el internet e inténtelo de nuevo.');
	}

	if (respuesta.status === 401 && token) {
		cerrarSesion();
		window.dispatchEvent(new Event(EVENTO_SESION_EXPIRADA));
	}
	if (!respuesta.ok) {
		throw new ApiError(respuesta.status, await mensajeDeError(respuesta));
	}
	return respuesta.status === 204 ? null : respuesta.json();
}

/** The server answers errors as RFC 7807 ProblemDetail: use its "detail" when there is one. */
async function mensajeDeError(respuesta) {
	try {
		const problema = await respuesta.json();
		// Spring's own validation errors come in English and without details
		if (respuesta.status === 400 && /^(Invalid request|Failed to read request)/.test(problema?.detail ?? '')) {
			return 'Algunos datos no son válidos. Revíselos e inténtelo de nuevo.';
		}
		if (typeof problema?.detail === 'string' && problema.detail) {
			return problema.detail;
		}
	} catch {
		// not JSON: fall through to the generic text
	}
	if (respuesta.status === 403) {
		return 'No tiene permiso para hacer esto.';
	}
	return `Error del servidor (${respuesta.status}). Inténtelo de nuevo.`;
}
