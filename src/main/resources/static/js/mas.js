/**
 * "Más" (#/mas): the phone menu for everything that does not fit in the bottom
 * bar. On desktop the sidebar already shows these.
 */

import { abrirCategorias } from './categorias.js';
import { el } from './dom.js';
import { puedeGestionarProductos } from './inventario.js';

const FILA = 'flex min-h-14 w-full items-center justify-between gap-3 px-4 py-3 text-left text-sm font-medium hover:bg-slate-50';
const GRUPO = 'divide-y divide-slate-100 overflow-hidden rounded-2xl bg-white shadow-sm ring-1 ring-slate-200';

/**
 * @param {HTMLElement} contenedor
 * @param {{rol: string}} usuario the logged-in account
 * @param {{cambiarClave: () => void, salir: () => void}} acciones
 */
export function pintarMas(contenedor, usuario, { cambiarClave, salir }) {
	const flecha = () => el('span', { class: 'text-lg text-slate-400', 'aria-hidden': 'true' }, '›');
	const enlace = (ruta, texto) => el('li', null,
		el('a', { href: `#/${ruta}`, class: `${FILA} text-slate-800` }, texto, flecha()));
	const boton = (texto, accion, color = 'text-slate-800') => {
		const b = el('button', { type: 'button', class: `${FILA} ${color}` }, texto, flecha());
		b.addEventListener('click', accion);
		return el('li', null, b);
	};
	// Same roles as the server: only ADMIN and SUPER_USER manage categories and accounts.
	const gestiona = puedeGestionarProductos(usuario.rol);

	contenedor.append(el('div', 'mx-auto max-w-md space-y-4',
		el('ul', GRUPO,
			enlace('resumen', 'Resumen de ventas'),
			enlace('kardex', 'Historial de movimientos'),
			gestiona && boton('Categorías', () => abrirCategorias(() => {})),
			gestiona && enlace('usuarios', 'Usuarios')),
		el('ul', GRUPO,
			boton('Cambiar contraseña', cambiarClave),
			boton('Cerrar sesión', salir, 'text-red-700'))));
}
