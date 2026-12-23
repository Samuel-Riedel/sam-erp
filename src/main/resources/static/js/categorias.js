/**
 * Product categories: the filter used by Inventario and the multi-product
 * window, and the small window where an ADMIN creates them.
 */

import { api } from './api.js';
import { avisar, el } from './dom.js';

const CAMPO = 'mt-1 block w-full rounded-lg border border-slate-300 bg-white px-3 py-2.5 text-base focus:border-marca-600 focus:outline-none focus:ring-2 focus:ring-marca-600/30';

/** A select "Todas las categorías" that fills itself; hidden while there are none. */
export function filtroCategorias(alCambiar) {
	const filtro = el('select', { 'aria-label': 'Filtrar por categoría', class: CAMPO.replace('mt-1 block w-full', 'w-full sm:w-auto') },
		el('option', { value: '' }, 'Todas las categorías'));
	filtro.hidden = true;
	filtro.addEventListener('change', alCambiar);
	const recargar = async () => {
		try {
			const categorias = await api('/api/categorias');
			const elegida = filtro.value;
			filtro.replaceChildren(el('option', { value: '' }, 'Todas las categorías'),
				...categorias.map((c) => el('option', { value: c.id }, c.nombre)));
			filtro.value = elegida;
			filtro.hidden = categorias.length === 0;
		} catch {
			// the filter is optional: the product list still works
		}
	};
	recargar();
	return { nodo: filtro, recargar, coincide: (p) => !filtro.value || String(p.categoriaId) === filtro.value };
}

/**
 * The same filter as a row of pills that scrolls sideways: "Todas", "Casa"...
 * Same shape as {@link filtroCategorias}; hidden while there are no categories.
 */
export function pastillasCategorias(alCambiar) {
	const nodo = el('div', { class: 'flex gap-2 overflow-x-auto p-0.5', role: 'group', 'aria-label': 'Filtrar por categoría' });
	nodo.hidden = true;
	let elegida = '';
	let categorias = [];
	const pintar = () => {
		nodo.replaceChildren(...[{ id: '', nombre: 'Todas' }, ...categorias].map((c) => {
			const activa = String(c.id) === elegida;
			const boton = el('button', {
				type: 'button', 'aria-pressed': String(activa),
				class: `h-10 shrink-0 rounded-full px-4 text-sm font-medium ${activa
					? 'bg-marca-700 text-white' : 'bg-white text-slate-700 ring-1 ring-slate-200 hover:bg-slate-50'}`,
			}, c.nombre);
			boton.addEventListener('click', () => {
				elegida = String(c.id);
				pintar();
				alCambiar();
			});
			return boton;
		}));
	};
	const recargar = async () => {
		try {
			categorias = await api('/api/categorias');
			pintar();
			nodo.hidden = categorias.length === 0;
		} catch {
			// the filter is optional: the product list still works
		}
	};
	recargar();
	return { nodo, recargar, coincide: (p) => !elegida || String(p.categoriaId) === elegida };
}

/** Three letters suggested from the name: "Vehículo" -> "VEH". */
function sugerirLetras(nombre) {
	return nombre.normalize('NFD').replace(/[^A-Za-z]/g, '').slice(0, 3).toUpperCase();
}

export function abrirCategorias(alTerminar) {
	const nombre = el('input', { id: 'cat-nombre', type: 'text', maxlength: 60, autocomplete: 'off', class: CAMPO, placeholder: 'Ej.: Casa' });
	const letras = el('input', { id: 'cat-letras', type: 'text', maxlength: 3, autocomplete: 'off', class: `${CAMPO} uppercase`, placeholder: 'CAS' });
	const lista = el('ul', 'divide-y divide-slate-100 rounded-lg ring-1 ring-slate-200');
	const error = el('p', { class: 'rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700', role: 'alert' });
	error.hidden = true;
	const guardar = el('button', { type: 'submit', class: 'rounded-lg bg-marca-700 px-4 py-2.5 text-sm font-semibold text-white hover:bg-marca-800 disabled:opacity-50' }, 'Agregar categoría');
	const cerrar = el('button', { type: 'button', class: 'rounded-lg px-4 py-2.5 text-sm font-medium text-slate-600 hover:bg-slate-100' }, 'Cerrar');
	let letrasAMano = false;
	nombre.addEventListener('input', () => {
		if (!letrasAMano) {
			letras.value = sugerirLetras(nombre.value);
		}
	});
	letras.addEventListener('input', () => { letrasAMano = letras.value !== ''; });

	const campo = (id, texto, control) => el('div', null,
		el('label', { for: id, class: 'block text-sm font-medium text-slate-700' }, texto), control);
	const formulario = el('form', { class: 'space-y-4 p-5', novalidate: true },
		el('h2', 'text-lg font-semibold text-slate-900', 'Categorías'),
		lista,
		campo('cat-nombre', 'Nombre', nombre),
		campo('cat-letras', 'Letras del código (3)', letras),
		error,
		el('div', 'flex justify-end gap-2', cerrar, guardar));
	const dialogo = el('dialog', {
		class: 'm-auto max-h-[calc(100dvh-2rem)] w-[calc(100%-2rem)] max-w-md overflow-y-auto rounded-2xl bg-white p-0 shadow-xl backdrop:bg-slate-900/50',
		'aria-label': 'Categorías',
	}, formulario);

	const fallo = (texto) => {
		error.textContent = texto;
		error.hidden = false;
	};
	const pintar = async () => {
		try {
			const categorias = await api('/api/categorias');
			lista.replaceChildren(...(categorias.length === 0
				? [el('li', 'px-3 py-2 text-sm text-slate-500', 'Todavía no hay categorías.')]
				: categorias.map((c) => el('li', 'flex justify-between gap-3 px-3 py-2 text-sm',
					el('span', 'text-slate-900', c.nombre),
					el('span', 'text-slate-500', `${c.prefijo}-0001…`)))));
		} catch (e) {
			fallo(e.message);
		}
	};
	formulario.addEventListener('submit', async (evento) => {
		evento.preventDefault();
		error.hidden = true;
		if (!nombre.value.trim() || !/^[A-Za-z]{3}$/.test(letras.value)) {
			fallo('Escriba el nombre y 3 letras sin tildes.');
			return;
		}
		guardar.disabled = true;
		try {
			const creada = await api('/api/categorias', { method: 'POST', body: { nombre: nombre.value.trim(), prefijo: letras.value } });
			avisar(`Categoría creada: ${creada.nombre} (${creada.prefijo}).`);
			nombre.value = '';
			letras.value = '';
			letrasAMano = false;
			await pintar();
		} catch (e) {
			fallo(e.message);
		} finally {
			guardar.disabled = false;
		}
	});
	cerrar.addEventListener('click', () => dialogo.close());
	dialogo.addEventListener('close', () => { dialogo.remove(); alTerminar(); });
	document.body.append(dialogo);
	dialogo.showModal();
	pintar();
	nombre.focus();
}
