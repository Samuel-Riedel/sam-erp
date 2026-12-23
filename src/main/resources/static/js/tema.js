/**
 * "Apariencia": the colour palette and light / dark mode of this device.
 * Only <html data-tema data-modo> change; the colours themselves live in app.css
 * (the page's security policy allows no inline styles). Kept in localStorage.
 */

import { el } from './dom.js';

const PALETAS = [
	{ id: 'treinta', nombre: 'Energía Treinta', sub: 'Sol y Esmeralda' },
	{ id: 'azul', nombre: 'Azul Fresco & Cian', sub: 'Limpieza Moderna' },
	{ id: 'esmeralda', nombre: 'Esmeralda & Coral', sub: 'SAM Evolucionado' },
	{ id: 'caribe', nombre: 'Caribe & Mango', sub: 'Tropical Fresco' },
	{ id: 'indigo', nombre: 'Índigo & Violeta', sub: 'Estilo Fintech' },
	{ id: 'coral', nombre: 'Coral & Marino', sub: 'Tienda Boutique' },
	{ id: 'lima', nombre: 'Lima & Carbón', sub: 'Frescura Cítrica' },
	{ id: 'naranja', nombre: 'Naranja & Azul', sub: 'Alta Energía' },
	{ id: 'oceano-sol', nombre: 'Océano & Sol', sub: 'Distribución Premium' },
	{ id: 'menta-lavanda', nombre: 'Lavanda & Menta', sub: 'Ropa Limpia' },
	{ id: 'terracota-oliva', nombre: 'Terracota & Oliva', sub: 'Cálido Artesanal' },
	{ id: 'fucsia-indigo', nombre: 'Fucsia & Índigo', sub: 'Pop Moderno' },
	{ id: 'cielo-limon', nombre: 'Cielo & Limón', sub: 'Frescura de Día' },
	{ id: 'bosque-dorado', nombre: 'Bosque & Oro', sub: 'Elegante' },
	{ id: 'uva-turquesa', nombre: 'Uva & Turquesa', sub: 'Floral Vibrante' },
	{ id: 'rojo-comercial', nombre: 'Rojo & Carbón', sub: 'Comercio Directo' },
	{ id: 'sam-clasico', nombre: 'SAM Clásico', sub: 'Teal Original' },
];
const MODOS = [{ id: 'claro', texto: '☀️ Claro' }, { id: 'oscuro', texto: '🌙 Oscuro' }];

// Private browsing or blocked storage: the choice simply lasts until the app is closed.
function leer(clave) {
	try { return localStorage.getItem(clave); } catch { return null; }
}
function guardar(clave, valor) {
	try { localStorage.setItem(clave, valor); } catch { /* not remembered */ }
}

function aplicar(tema, modo) {
	const raiz = document.documentElement;
	raiz.dataset.tema = PALETAS.some((p) => p.id === tema) ? tema : PALETAS[0].id;
	raiz.dataset.modo = modo === 'oscuro' ? 'oscuro' : 'claro';
	// The browser's own bar takes the colour of the app's header.
	document.querySelector('meta[name="theme-color"]')
		?.setAttribute('content', raiz.dataset.modo === 'oscuro' ? '#161c26' : '#ffffff');
}

export function iniciarTema() {
	aplicar(leer('sam.tema'), leer('sam.modo'));
}

/** "Energía Treinta · Claro": what is in use now. */
export function nombreApariencia() {
	const { tema, modo } = document.documentElement.dataset;
	const paleta = PALETAS.find((p) => p.id === tema) ?? PALETAS[0];
	return `${paleta.nombre} · ${modo === 'oscuro' ? 'Oscuro' : 'Claro'}`;
}

/** Window to try palettes and modes; the app changes at once behind it. */
export function abrirApariencia(alCerrar = () => {}) {
	const botones = [];
	const marcar = () => {
		const actual = document.documentElement.dataset;
		for (const { boton, clave, id } of botones) {
			boton.setAttribute('aria-pressed', String(actual[clave] === id));
		}
	};
	const opcion = (clave, id, clases, ...hijos) => {
		const boton = el('button', { type: 'button', class: clases }, ...hijos);
		boton.addEventListener('click', () => {
			const actual = document.documentElement.dataset;
			const nuevo = { tema: actual.tema, modo: actual.modo, [clave]: id };
			aplicar(nuevo.tema, nuevo.modo);
			guardar(`sam.${clave}`, id);
			marcar();
		});
		botones.push({ boton, clave, id });
		return boton;
	};
	const punto = (cual) => el('span', `punto punto-${cual}`);

	const modos = el('div', { class: 'grid grid-cols-2 gap-2', role: 'group', 'aria-label': 'Modo' },
		...MODOS.map((m) => opcion('modo', m.id,
			'min-h-11 rounded-full text-sm font-semibold ring-1 ring-borde aria-pressed:bg-pill aria-pressed:text-pill-texto aria-pressed:ring-pill',
			m.texto)));
	const paletas = el('div', { class: 'grid grid-cols-2 gap-2 sm:grid-cols-4', role: 'group', 'aria-label': 'Colores' },
		...PALETAS.map((p) => opcion('tema', p.id,
			'flex flex-col items-start gap-1 rounded-xl p-3 text-left ring-1 ring-borde aria-pressed:ring-2 aria-pressed:ring-acento aria-pressed:bg-acento-suave',
			el('span', { class: 'flex gap-1', 'data-muestra': p.id, 'aria-hidden': 'true' },
				punto('cta'), punto('barra'), punto('badge')),
			el('span', 'text-sm font-semibold leading-tight', p.nombre),
			el('span', 'text-xs text-tenue', p.sub))));
	const listo = el('button', {
		type: 'button', class: 'min-h-11 w-full rounded-xl bg-cta text-sm font-bold text-cta-texto hover:bg-cta-hover',
	}, 'Listo');

	const dialogo = el('dialog', {
		class: 'm-auto max-h-[90dvh] w-[calc(100%-1.5rem)] max-w-2xl rounded-2xl p-0 shadow-xl ring-1 ring-borde backdrop:bg-slate-900/40',
		'aria-label': 'Apariencia',
	}, el('div', 'space-y-4 p-4',
		el('h2', 'text-lg font-semibold', 'Apariencia'),
		modos,
		paletas,
		el('div', 'sticky bottom-0 -mx-4 -mb-4 border-t border-borde bg-superficie p-3', listo)));
	listo.addEventListener('click', () => dialogo.close());
	dialogo.addEventListener('close', () => { dialogo.remove(); alCerrar(); });
	document.body.append(dialogo);
	marcar();
	dialogo.showModal();
}
