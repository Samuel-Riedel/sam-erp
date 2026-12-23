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
import { ponerCabecera, protegerSalida, puedeSalir } from './dom.js';
import { pintarPanelRecompras } from './inicio.js';
import { pintarInventario } from './inventario.js';
import { pintarKardex } from './kardex.js';
import { pintarClientes } from './clientes.js';
import { pintarResumen } from './resumen.js';
import { abrirCambioPassword } from './cuenta.js';
import { pintarUsuarios } from './usuarios.js';
import { pintarVender } from './vender.js';
import { pintarMas } from './mas.js';

/** Role hierarchy (business rule 6): SUPER_USER > ADMIN > USER. */
const NIVEL_ROL = { USER: 1, ADMIN: 2, SUPER_USER: 3 };

/**
 * App screens. {@code rolMinimo} hides the screen from lower roles; the
 * server checks permissions again on every request anyway.
 */
const SECCIONES = [
	{ id: 'inicio', titulo: 'Inicio', rolMinimo: 'USER' },
	{ id: 'inventario', titulo: 'Inventario', rolMinimo: 'USER' },
	{ id: 'vender', titulo: 'Nueva venta', corto: 'Vender', rolMinimo: 'USER' },
	{ id: 'clientes', titulo: 'Clientes', rolMinimo: 'USER' },
	{ id: 'resumen', titulo: 'Resumen de ventas', rolMinimo: 'USER' },
	{ id: 'kardex', titulo: 'Historial', rolMinimo: 'USER' },
	{ id: 'usuarios', titulo: 'Usuarios', rolMinimo: 'ADMIN' },
	{ id: 'mas', titulo: 'Más', rolMinimo: 'USER' },
];

/** Phone bottom bar, in order; "Vender" sits in the middle. */
const BARRA_INFERIOR = ['inicio', 'inventario', 'vender', 'clientes', 'mas'];
/** Desktop sidebar ("+ Nueva venta" is its own button above these links). */
const BARRA_LATERAL = ['inicio', 'inventario', 'clientes', 'resumen', 'kardex', 'usuarios'];

const $ = (id) => document.getElementById(id);

let usuario = null;
let hashActual = location.hash;
let seccionActual = null;
let volverDeKardex = 'mas';
/** Last main tab visited: where the "←" of "Más" goes back to (an installed iPhone app has no back button). */
let ultimaPestana = 'inicio';

// --- start --------------------------------------------------------------------

iniciarReloj();
window.addEventListener(EVENTO_SESION_EXPIRADA, () => mostrarLogin('Su sesión terminó. Vuelva a entrar.'));
window.addEventListener('hashchange', alCambiarRuta);
// A screen tidied its own address (no hashchange): remember it.
window.addEventListener('sam:ruta', () => { hashActual = location.hash; });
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
	protegerSalida(null);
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
		mostrarErrorLogin('Escriba su usuario (o su email) y su contraseña.');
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

async function salir() {
	if (!await puedeSalir()) {
		return;
	}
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
	// Phones show only the name; wider screens add the role.
	const rol = document.createElement('span');
	rol.className = 'hidden md:inline';
	rol.textContent = ` · ${usuario.rol}`;
	$('badge-usuario').replaceChildren(usuario.nombre, rol);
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

	const visibles = seccionesVisibles();
	const buscar = (id) => visibles.find((s) => s.id === id);

	for (const seccion of BARRA_LATERAL.map(buscar).filter(Boolean)) {
		const enlace = crearEnlace(seccion,
			'nav-link flex items-center gap-3 rounded-lg px-3 py-2.5 text-sm font-medium text-slate-600 hover:bg-slate-100');
		enlace.append(seccion.titulo);
		lateral.append(enlace);
	}

	for (const seccion of BARRA_INFERIOR.map(buscar)) {
		const enlace = crearEnlace(seccion,
			'nav-tab flex min-h-14 flex-1 flex-col items-center justify-end gap-0.5 pb-1.5 pt-1 text-[11px] font-medium text-slate-500');
		if (seccion.id === 'vender') {
			// The star of the bar: a raised round button.
			const icono = enlace.firstElementChild;
			icono.classList.replace('text-slate-400', 'text-white');
			const circulo = document.createElement('span');
			circulo.className = '-mt-6 flex h-12 w-12 items-center justify-center rounded-full bg-marca-700 shadow-lg ring-4 ring-white';
			circulo.append(icono);
			enlace.append(circulo);
		}
		enlace.append(seccion.corto ?? seccion.titulo);
		inferior.append(enlace);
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

/** Leaving a screen with unsaved work (the sale basket) asks first. */
async function alCambiarRuta() {
	const destino = location.hash;
	if (destino !== hashActual && usuario) {
		// Stay where we were while the question is on screen.
		history.replaceState(null, '', hashActual);
		if (!await puedeSalir()) {
			return;
		}
		history.replaceState(null, '', destino);
	}
	mostrarSeccionActual();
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

	// On the phone, screens reached through "Más" keep that tab highlighted.
	const pestana = BARRA_INFERIOR.includes(seccion.id) ? seccion.id : 'mas';
	hashActual = location.hash;
	// "← " on the phone: screens opened from "Más" go back there, and the history
	// opened from a product goes back to Inventario.
	if (seccion.id === 'kardex' && seccionActual !== 'kardex') {
		volverDeKardex = seccionActual === 'inventario' ? 'inventario' : 'mas';
	}
	seccionActual = seccion.id;
	if (seccion.id !== 'mas' && BARRA_INFERIOR.includes(seccion.id)) {
		ultimaPestana = seccion.id;
	}
	protegerSalida(null);

	document.querySelectorAll('.nav-link, .nav-tab, .nav-cta').forEach((enlace) => {
		const activa = enlace.classList.contains('nav-tab') ? pestana : seccion.id;
		if (enlace.dataset.seccion === activa) {
			enlace.setAttribute('aria-current', 'page');
		} else {
			enlace.removeAttribute('aria-current');
		}
	});
	const destino = { mas: ultimaPestana, resumen: 'mas', usuarios: 'mas', kardex: volverDeKardex }[seccion.id];
	ponerCabecera(seccion.titulo, destino ? () => { location.hash = `#/${destino}`; } : null);
	document.title = `${seccion.titulo} · SAM`;
	pintarSeccion(seccion, parametros);
}

function pintarSeccion(seccion, parametros) {
	const contenido = $('contenido');
	contenido.replaceChildren();

	if (seccion.id === 'vender') {
		pintarVender(contenido, parametros);
		return;
	}
	if (seccion.id === 'mas') {
		pintarMas(contenido, usuario, { cambiarClave: () => abrirCambioPassword(mostrarUsuario), salir });
		return;
	}
	if (seccion.id === 'inventario') {
		pintarInventario(contenido, usuario, parametros);
		return;
	}
	if (seccion.id === 'kardex') {
		pintarKardex(contenido, parametros);
		return;
	}
	if (seccion.id === 'resumen') {
		pintarResumen(contenido);
		return;
	}
	if (seccion.id === 'clientes') {
		pintarClientes(contenido, usuario);
		return;
	}

	if (seccion.id === 'usuarios') {
		pintarUsuarios(contenido, usuario);
		return;
	}

	// inicio
	const saludo = document.createElement('h2');
	saludo.className = 'mb-4 text-xl font-semibold text-slate-900';
	saludo.textContent = `Hola, ${primerNombre(usuario.nombre)}`;
	contenido.append(saludo);
	pintarPanelRecompras(contenido);
}

function primerNombre(nombre) {
	return nombre.split(/[\s(]/)[0] || nombre;
}
