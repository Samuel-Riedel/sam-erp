/**
 * SAM app shell: login, navigation (sidebar on desktop, bottom bar on
 * phones), user badge and the Honduras clock.
 *
 * Screens are chosen by the address hash (#/inicio, #/clientes, ...), so the
 * browser's back button works and each screen can be bookmarked.
 *
 * Text from the server is always written with textContent, never as HTML,
 * so a customer called "<script>" is shown as text and never runs.
 */

import {
	ApiError, EVENTO_SESION_EXPIRADA, cerrarSesion, iniciarSesion, leerSesion, refrescarUsuario,
} from './api.js';
import { iniciarReloj } from './honduras.js';
import { pintarPanelRecompras } from './inicio.js';
import { pintarInventario } from './inventario.js';
import { pintarKardex } from './kardex.js';
import { pintarClientes } from './clientes.js';
import { abrirCambioPassword } from './cuenta.js';

/** Role hierarchy (business rule 6): SUPER_USER > ADMIN > USER. */
const NIVEL_ROL = { USER: 1, ADMIN: 2, SUPER_USER: 3 };

/**
 * App screens. {@code rolMinimo} hides the screen from lower roles; the
 * server checks permissions again on every request anyway.
 */
const SECCIONES = [
	{ id: 'inicio', titulo: 'Inicio', corto: 'Inicio', rolMinimo: 'USER',
		texto: 'Aquí verá los clientes por contactar y las recompras próximas.' },
	{ id: 'inventario', titulo: 'Inventario', corto: 'Inventario', rolMinimo: 'USER',
		texto: 'Aquí verá los productos y podrá registrar entradas y salidas.' },
	{ id: 'clientes', titulo: 'Clientes', corto: 'Clientes', rolMinimo: 'USER',
		texto: 'Aquí podrá buscar y registrar clientes.' },
	{ id: 'kardex', titulo: 'Kardex', corto: 'Kardex', rolMinimo: 'USER',
		texto: 'Aquí verá el historial de movimientos: quién movió qué y cuándo.' },
	{ id: 'usuarios', titulo: 'Usuarios', corto: 'Usuarios', rolMinimo: 'ADMIN',
		texto: 'Aquí podrá crear y desactivar cuentas de usuario.' },
];

const $ = (id) => document.getElementById(id);

let usuario = null;

// --- start --------------------------------------------------------------------

iniciarReloj();
window.addEventListener(EVENTO_SESION_EXPIRADA, () => mostrarLogin('Su sesión terminó. Vuelva a entrar.'));
window.addEventListener('hashchange', mostrarSeccionActual);
$('form-login').addEventListener('submit', alEnviarLogin);
document.querySelectorAll('[data-accion="salir"]').forEach((boton) => boton.addEventListener('click', salir));
document.querySelectorAll('[data-accion="cuenta"]').forEach((boton) => boton.addEventListener('click',
	() => abrirCambioPassword(mostrarUsuario)));
registrarServiceWorker();
arrancar();

/**
 * Installable app + screen without internet (see /sw.js). Browsers only allow it on
 * HTTPS or localhost: on http://<LAN IP> it is skipped and the app works as a normal page.
 */
function registrarServiceWorker() {
	if (!('serviceWorker' in navigator) || !window.isSecureContext) {
		return;
	}
	navigator.serviceWorker.register('/sw.js').catch((error) => {
		console.warn('SAM: no se pudo activar el modo sin conexión', error);
	});
}

async function arrancar() {
	const sesion = leerSesion();
	if (!sesion) {
		mostrarLogin();
		return;
	}
	try {
		// Re-read the account: its role may have changed, or it may have been deactivated.
		mostrarApp(await refrescarUsuario());
	} catch (error) {
		if (error instanceof ApiError && error.status === 0) {
			// No connection: open with the saved data; the next request will retry.
			mostrarApp(sesion.usuario);
		} else if (!(error instanceof ApiError && error.status === 401)) {
			// 401 already showed the login (EVENTO_SESION_EXPIRADA)
			mostrarLogin('No se pudo comprobar la sesión. Vuelva a entrar.');
		}
	}
}

// --- login / logout -----------------------------------------------------------

function mostrarLogin(mensaje) {
	usuario = null;
	document.title = 'SAM';
	$('vista-cargando').hidden = true;
	$('vista-app').hidden = true;
	$('vista-login').hidden = false;
	$('login-clave').value = '';
	mostrarErrorLogin(mensaje);
	$('login-usuario').focus();
}

async function alEnviarLogin(evento) {
	evento.preventDefault();
	const username = $('login-usuario').value.trim();
	const password = $('login-clave').value;
	if (!username || !password) {
		mostrarErrorLogin('Escriba su usuario y su contraseña.');
		return;
	}

	const boton = $('login-boton');
	boton.disabled = true;
	boton.textContent = 'Entrando…';
	mostrarErrorLogin(null);
	try {
		const sesion = await iniciarSesion(username, password);
		$('login-clave').value = '';
		mostrarApp(sesion.usuario);
	} catch (error) {
		mostrarErrorLogin(error instanceof ApiError && error.status === 401
			? 'Usuario o contraseña incorrectos.'
			: error.message);
		$('login-clave').select();
	} finally {
		boton.disabled = false;
		boton.textContent = 'Entrar';
	}
}

function mostrarErrorLogin(mensaje) {
	const caja = $('login-error');
	caja.textContent = mensaje ?? '';
	caja.hidden = !mensaje;
}

function salir() {
	cerrarSesion();
	history.replaceState(null, '', '#/inicio');
	mostrarLogin();
}

// --- app shell ----------------------------------------------------------------

function mostrarApp(datosUsuario) {
	mostrarUsuario(datosUsuario);
	pintarMenus();
	$('vista-cargando').hidden = true;
	$('vista-login').hidden = true;
	$('vista-app').hidden = false;
	mostrarSeccionActual();
}

function mostrarUsuario(datosUsuario) {
	usuario = datosUsuario;
	$('badge-usuario').textContent = `${usuario.nombre} · ${usuario.rol}`;
	$('badge-usuario').title = `${usuario.nombre} (${usuario.username}) · ${usuario.rol} · Cambiar contraseña`;
}

function seccionesVisibles() {
	const nivel = NIVEL_ROL[usuario.rol] ?? 0;
	return SECCIONES.filter((s) => nivel >= NIVEL_ROL[s.rolMinimo]);
}

function pintarMenus() {
	const lateral = $('nav-lateral');
	const inferior = $('nav-inferior');
	lateral.replaceChildren();
	inferior.replaceChildren();

	for (const seccion of seccionesVisibles()) {
		const enlaceLateral = crearEnlace(seccion,
			'nav-link flex items-center gap-3 rounded-lg px-3 py-2.5 text-sm font-medium text-slate-600 hover:bg-slate-100');
		enlaceLateral.append(seccion.titulo);
		lateral.append(enlaceLateral);

		const enlaceInferior = crearEnlace(seccion,
			'nav-link flex flex-1 flex-col items-center gap-0.5 py-2 text-[11px] font-medium text-slate-500');
		enlaceInferior.append(seccion.corto);
		inferior.append(enlaceInferior);
	}
}

function crearEnlace(seccion, clases) {
	const enlace = document.createElement('a');
	enlace.href = `#/${seccion.id}`;
	enlace.className = clases;
	enlace.dataset.seccion = seccion.id;
	const icono = $('iconos').content.querySelector(`[data-icono="${seccion.id}"]`);
	if (icono) {
		enlace.append(icono.cloneNode(true));
	}
	return enlace;
}

/** Shows the screen named in the hash; unknown or not allowed → Inicio. */
function mostrarSeccionActual() {
	if (!usuario) {
		return;
	}
	// "#/kardex?producto=3" -> section "kardex", parameters {producto: "3"}
	const [pedida, consulta = ''] = location.hash.replace(/^#\/?/, '').split('?');
	const seccion = seccionesVisibles().find((s) => s.id === pedida) ?? SECCIONES[0];
	const parametros = new URLSearchParams(pedida === seccion.id ? consulta : '');
	if (pedida !== seccion.id) {
		history.replaceState(null, '', `#/${seccion.id}`);
	}

	document.querySelectorAll('.nav-link').forEach((enlace) => {
		if (enlace.dataset.seccion === seccion.id) {
			enlace.setAttribute('aria-current', 'page');
		} else {
			enlace.removeAttribute('aria-current');
		}
	});
	$('titulo-seccion').textContent = seccion.titulo;
	document.title = `${seccion.titulo} · SAM`;
	pintarSeccion(seccion, parametros);
}

function pintarSeccion(seccion, parametros) {
	const contenido = $('contenido');
	contenido.replaceChildren();

	if (seccion.id === 'inventario') {
		pintarInventario(contenido);
		return;
	}
	if (seccion.id === 'kardex') {
		pintarKardex(contenido, parametros);
		return;
	}
	if (seccion.id === 'clientes') {
		pintarClientes(contenido);
		return;
	}

	if (seccion.id === 'inicio') {
		const saludo = document.createElement('h2');
		saludo.className = 'mb-4 text-xl font-semibold text-slate-900';
		saludo.textContent = `Hola, ${primerNombre(usuario.nombre)}`;
		contenido.append(saludo);
		pintarPanelRecompras(contenido);
		return;
	}

	// Placeholder; Usuarios has no screen yet.
	const tarjeta = document.createElement('section');
	tarjeta.className = 'mt-4 rounded-2xl bg-white p-6 text-slate-600 shadow-sm ring-1 ring-slate-200';
	const titulo = document.createElement('h3');
	titulo.className = 'font-semibold text-slate-900';
	titulo.textContent = seccion.titulo;
	const texto = document.createElement('p');
	texto.className = 'mt-1 text-sm';
	texto.textContent = `${seccion.texto} (En construcción.)`;
	tarjeta.append(titulo, texto);
	contenido.append(tarjeta);
}

function primerNombre(nombre) {
	return nombre.split(/[\s(]/)[0] || nombre;
}
