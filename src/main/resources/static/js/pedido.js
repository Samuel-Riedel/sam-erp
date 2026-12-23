/**
 * "Recibir stock": a whole delivery in one go. The user searches products, taps
 * "+" once per unit or types the exact quantity, and saves the list with one
 * button. Sales have their own screen (vender.js), which reuses the helpers here.
 *
 * The server saves every line as its own kardex movement, all together or none
 * (POST /api/inventario/pedidos).
 */

import { api } from './api.js';
import { pastillasCategorias } from './categorias.js';
import { avisar, confirmar, el, notaPlegable } from './dom.js';
import { miniatura } from './fotos.js';

const MAXIMO_CANTIDAD = 1_000_000;
const MAXIMO_LINEAS = 100; // same limit as the server

/**
 * Turns what the user typed into a quantity: '' or rubbish → 0, never negative,
 * never more than the server accepts.
 */
export function leerCantidad(texto) {
	const n = Number.parseInt(String(texto ?? '').trim(), 10);
	if (!Number.isInteger(n) || n < 0) {
		return 0;
	}
	return Math.min(n, MAXIMO_CANTIDAD);
}

/**
 * The lines to send: only products with a quantity above 0.
 *
 * @param {Map<number, number>} cantidades productoId → quantity
 */
export function lineasDelPedido(cantidades) {
	return [...cantidades]
		.filter(([, cantidad]) => cantidad > 0)
		.map(([productoId, cantidad]) => ({ productoId, cantidad }));
}

/** Products whose name, SKU or presentation contain the text (any case, accents ignored). */
export function filtrarProductos(productos, texto) {
	const normalizar = (s) => String(s ?? '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase();
	const buscado = normalizar(texto).trim();
	if (!buscado) {
		return productos;
	}
	return productos.filter((p) =>
		[p.nombre, p.codigoSku, p.presentacion].some((campo) => normalizar(campo).includes(buscado)));
}

/**
 * Opens the window to receive several products.
 *
 * @param {() => void} alTerminar called after a successful save (to reload the list behind)
 */
export function abrirPedido(alTerminar) {
	/** @type {Map<number, number>} productoId → quantity */
	const cantidades = new Map();
	/** @type {Map<number, object>} productoId → product as the server sent it */
	const productos = new Map();
	let soloElegidos = false;

	const buscador = el('input', {
		type: 'search', autocomplete: 'off', 'aria-label': 'Buscar producto', placeholder: 'Buscar producto...',
		class: 'block h-11 w-full rounded-full border border-slate-300 bg-white px-4 text-base focus:border-marca-600 focus:outline-none focus:ring-2 focus:ring-marca-600/30',
	});
	const verElegidos = el('input', { type: 'checkbox', class: 'h-4 w-4 accent-marca-700' });
	const etiquetaElegidos = el('span', null, 'Ver solo los elegidos');
	const lista = el('ul', 'space-y-2');
	const motivo = el('input', {
		type: 'text', maxlength: 255, 'aria-label': 'Nota (opcional)', placeholder: 'Ej.: Compra a proveedor',
		class: 'block w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm focus:border-marca-600 focus:outline-none focus:ring-2 focus:ring-marca-600/30',
	});
	const resumen = el('p', { class: 'text-sm text-slate-700', 'aria-live': 'polite' });
	const error = el('p', { class: 'rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700', role: 'alert', hidden: true });
	const vaciar = el('button', {
		type: 'button', class: 'min-h-12 rounded-xl px-4 text-sm font-medium text-slate-600 hover:bg-slate-100 disabled:opacity-40',
	}, 'Vaciar');
	const guardar = el('button', {
		type: 'button',
		class: 'min-h-12 flex-1 rounded-xl bg-marca-700 px-4 text-sm font-semibold text-white hover:bg-marca-800 disabled:opacity-50',
	});
	const cerrar = el('button', {
		type: 'button', 'aria-label': 'Cerrar',
		class: 'h-10 w-10 shrink-0 rounded-lg text-xl leading-none text-slate-500 hover:bg-slate-100',
	}, '×');

	const categoria = pastillasCategorias(() => pintarLista());

	const dialogo = el('dialog', {
		class: 'm-0 h-dvh max-h-dvh w-full max-w-none bg-slate-100 p-0 backdrop:bg-slate-900/50 sm:m-auto sm:h-[calc(100dvh-2rem)] sm:max-w-2xl sm:rounded-2xl sm:shadow-xl',
		'aria-label': 'Recibir stock',
	}, el('div', 'flex h-full flex-col',
		el('div', 'space-y-2 border-b border-slate-200 bg-white p-4 pb-3',
			el('div', 'flex items-center justify-between gap-3',
				el('h2', 'text-lg font-semibold text-slate-900', 'Recibir stock'),
				cerrar),
			buscador,
			categoria.nodo,
			el('label', 'inline-flex items-center gap-2 text-xs text-slate-500', verElegidos, etiquetaElegidos)),
		el('div', 'min-h-0 flex-1 overflow-y-auto p-3', lista),
		el('div', 'space-y-2 border-t border-slate-200 bg-white p-4 pb-[calc(1rem+env(safe-area-inset-bottom))]',
			notaPlegable(motivo),
			resumen,
			error,
			el('div', 'flex gap-2', vaciar, guardar))));

	/** Rows currently on screen, so a tap updates one row without rebuilding (and losing focus). */
	const filas = new Map();

	const cantidadDe = (id) => cantidades.get(id) ?? 0;

	function fijar(id, cantidad) {
		if (cantidad > 0) {
			cantidades.set(id, cantidad);
		} else {
			cantidades.delete(id);
		}
		error.hidden = true;
		filas.get(id)?.();
		actualizarPie();
	}

	function fila(p) {
		const boton = (signo, etiqueta) => el('button', {
			type: 'button', 'aria-label': `${etiqueta} una unidad de ${p.nombre}`,
			class: 'h-10 w-10 shrink-0 rounded-lg text-xl font-semibold text-marca-700 hover:bg-marca-50 disabled:opacity-30',
		}, signo);
		const menos = boton('−', 'Quitar');
		const mas = boton('+', 'Añadir');
		const campo = el('input', {
			type: 'text', inputmode: 'numeric', placeholder: '0', 'aria-label': `Cantidad de ${p.nombre}`,
			class: 'h-10 w-14 rounded-lg bg-transparent text-center text-base font-semibold focus:bg-white focus:outline-none focus:ring-2 focus:ring-marca-600/40',
		});
		const stock = el('span', null);
		const nodo = el('li', null,
			miniatura(p),
			el('div', 'min-w-0 flex-1 basis-24',
				el('p', 'break-words text-sm font-semibold text-slate-900', p.nombre),
				el('p', 'text-xs text-slate-500', p.presentacion ? `${p.presentacion} · ` : '', stock)),
			el('div', 'ml-auto flex items-center rounded-lg bg-white ring-1 ring-slate-200', menos, campo, mas));

		function actualizar() {
			const n = cantidadDe(p.id);
			if (document.activeElement !== campo) {
				campo.value = n > 0 ? String(n) : '';
			}
			stock.textContent = n > 0 ? `Stock ${p.stockActual} → ${p.stockActual + n}` : `Stock ${p.stockActual}`;
			stock.className = n > 0 ? 'font-semibold text-marca-800' : '';
			menos.disabled = n === 0;
			mas.disabled = n >= MAXIMO_CANTIDAD;
			nodo.className = `flex flex-wrap items-center gap-3 rounded-2xl p-3 ${n > 0 ? 'bg-marca-50 ring-2 ring-marca-600' : 'bg-white ring-1 ring-slate-200'}`;
		}

		mas.addEventListener('click', () => fijar(p.id, cantidadDe(p.id) + 1));
		menos.addEventListener('click', () => fijar(p.id, cantidadDe(p.id) - 1));
		campo.addEventListener('input', () => fijar(p.id, leerCantidad(campo.value)));
		campo.addEventListener('blur', actualizar);
		campo.addEventListener('focus', () => campo.select());
		// Enter in a quantity must not do anything surprising: just leave the field.
		campo.addEventListener('keydown', (evento) => {
			if (evento.key === 'Enter') {
				evento.preventDefault();
				campo.blur();
			}
		});

		actualizar();
		return { nodo, actualizar };
	}

	function pintarLista() {
		filas.clear();
		let visibles = filtrarProductos([...productos.values()], buscador.value).filter(categoria.coincide);
		if (soloElegidos) {
			visibles = visibles.filter((p) => cantidadDe(p.id) > 0);
		}
		if (visibles.length === 0) {
			let texto = 'Ningún producto coincide con la búsqueda.';
			if (productos.size === 0) {
				texto = 'Todavía no hay productos activos.';
			} else if (soloElegidos && cantidades.size === 0) {
				texto = 'Todavía no ha elegido ningún producto.';
			}
			lista.replaceChildren(el('li', 'py-8 text-center text-sm text-slate-500', texto));
			return;
		}
		lista.replaceChildren(...visibles.map((p) => {
			const f = fila(p);
			filas.set(p.id, f.actualizar);
			return f.nodo;
		}));
	}

	function actualizarPie() {
		const lineas = lineasDelPedido(cantidades);
		const unidades = lineas.reduce((total, l) => total + l.cantidad, 0);
		resumen.textContent = lineas.length === 0 ? 'Ningún producto elegido.'
			: `${lineas.length} ${lineas.length === 1 ? 'producto' : 'productos'} · ${unidades} ${unidades === 1 ? 'unidad' : 'unidades'}`;
		if (lineas.length > MAXIMO_LINEAS) {
			resumen.append(el('span', 'block text-red-700', `Máximo ${MAXIMO_LINEAS} productos por vez.`));
		}
		etiquetaElegidos.textContent = `Ver solo los elegidos (${lineas.length})`;
		vaciar.disabled = lineas.length === 0;
		guardar.textContent = `Guardar stock${unidades > 0 ? ` (${unidades} ${unidades === 1 ? 'ud' : 'uds'})` : ''}`;
		guardar.disabled = lineas.length === 0 || lineas.length > MAXIMO_LINEAS;
	}

	async function cargarProductos() {
		for (const p of await api('/api/productos')) {
			productos.set(p.id, p);
		}
		pintarLista();
		actualizarPie();
	}

	let espera = null;
	buscador.addEventListener('input', () => {
		clearTimeout(espera);
		espera = setTimeout(pintarLista, 150);
	});
	verElegidos.addEventListener('change', () => {
		soloElegidos = verElegidos.checked;
		pintarLista();
	});
	vaciar.addEventListener('click', () => {
		cantidades.clear();
		pintarLista();
		actualizarPie();
	});

	// Closing with chosen products by mistake would lose the work: ask first.
	async function pedirCierre() {
		if (cantidades.size === 0 || await confirmar('¿Cerrar sin guardar?',
			'Se perderán los productos elegidos.', 'Cerrar sin guardar', { peligro: true })) {
			dialogo.close();
		}
	}
	cerrar.addEventListener('click', pedirCierre);
	dialogo.addEventListener('cancel', (evento) => { // Esc key / Android back
		evento.preventDefault();
		pedirCierre();
	});
	dialogo.addEventListener('close', () => dialogo.remove());

	guardar.addEventListener('click', async () => {
		if (guardar.disabled) {
			return;
		}
		const lineas = lineasDelPedido(cantidades);
		guardar.disabled = true;
		error.hidden = true;
		try {
			await api('/api/inventario/pedidos', {
				method: 'POST',
				body: { tipoMovimiento: 'ENTRADA', motivo: motivo.value.trim() || null, lineas },
			});
			cantidades.clear();
			dialogo.close();
			const unidades = lineas.reduce((total, l) => total + l.cantidad, 0);
			avisar(`Stock recibido: ${lineas.length} ${lineas.length === 1 ? 'producto' : 'productos'}, ${unidades} ${unidades === 1 ? 'unidad' : 'unidades'}.`);
			alTerminar();
		} catch (e) {
			error.textContent = `${e.message} No se guardó nada: corrija y vuelva a intentarlo.`;
			error.hidden = false;
			actualizarPie();
		}
	});

	document.body.append(dialogo);
	lista.replaceChildren(el('li', 'py-8 text-center text-sm text-slate-500', 'Cargando productos…'));
	actualizarPie();
	dialogo.showModal();
	cargarProductos().catch((e) => {
		lista.replaceChildren(el('li', { class: 'py-8 text-center text-sm text-red-700', role: 'alert' }, e.message));
	});
}
