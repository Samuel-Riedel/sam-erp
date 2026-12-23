/**
 * "Vender varios" / "Entrada de varios": several products in one go (Kike's
 * request of 2026-12-18). Instead of one window per product, the user searches
 * products, taps "+" once per unit (1, 2, 3...) or types the exact quantity,
 * and saves the whole list with one button.
 *
 * The server saves every line as its own kardex movement, all together or none
 * (POST /api/inventario/pedidos): if one product has not enough stock, nothing
 * is saved and the list stays here to fix it.
 */

import { api } from './api.js';
import { avisar, confirmar, el } from './dom.js';
import { fechaCorta, hoyHonduras, sumarDias } from './honduras.js';
import { crearSelectorCliente } from './inventario.js';
import { filtroCategorias } from './categorias.js';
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
 * Opens the multi-product window.
 *
 * @param {'SALIDA'|'ENTRADA'} tipo
 * @param {() => void} alTerminar called after a successful save (to reload the list behind)
 */
export function abrirPedido(tipo, alTerminar) {
	const esSalida = tipo === 'SALIDA';
	/** @type {Map<number, number>} productoId → quantity */
	const cantidades = new Map();
	/** @type {Map<number, object>} productoId → product as the server sent it */
	const productos = new Map();
	let cliente = null;
	let soloElegidos = false;

	const buscador = el('input', {
		type: 'search', autocomplete: 'off', 'aria-label': 'Buscar producto',
		placeholder: 'Buscar producto por nombre o PROD-0001',
		class: 'block w-full rounded-lg border border-slate-300 px-3 py-2.5 text-base focus:border-marca-600 focus:outline-none focus:ring-2 focus:ring-marca-600/30',
	});
	const verElegidos = el('input', { type: 'checkbox', class: 'h-4 w-4 accent-marca-700' });
	const etiquetaElegidos = el('span', null, 'Ver solo los elegidos');
	const lista = el('ul', 'divide-y divide-slate-100');
	const motivo = el('input', {
		type: 'text', maxlength: 255, 'aria-label': 'Motivo (opcional)',
		placeholder: esSalida ? 'Motivo (opcional), ej.: Venta' : 'Motivo (opcional), ej.: Compra a proveedor',
		class: 'block w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-marca-600 focus:outline-none focus:ring-2 focus:ring-marca-600/30',
	});
	const resumen = el('p', { class: 'text-sm text-slate-700', 'aria-live': 'polite' });
	const recompra = el('p', 'text-xs text-slate-500');
	const error = el('p', { class: 'rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700', role: 'alert', hidden: true });
	const vaciar = el('button', {
		type: 'button', class: 'rounded-lg px-3 py-2.5 text-sm font-medium text-slate-600 hover:bg-slate-100 disabled:opacity-40',
	}, 'Vaciar');
	const guardar = el('button', {
		type: 'button',
		class: `rounded-lg px-4 py-2.5 text-sm font-semibold text-white disabled:opacity-50 ${esSalida ? 'bg-slate-800 hover:bg-slate-900' : 'bg-marca-700 hover:bg-marca-800'}`,
	});
	const cerrar = el('button', {
		type: 'button', 'aria-label': 'Cerrar',
		class: 'rounded-lg px-3 py-1.5 text-xl leading-none text-slate-500 hover:bg-slate-100',
	}, '×');

	const categoria = filtroCategorias(() => pintarLista());
	const selectorCliente = esSalida
		? crearSelectorCliente((c) => { cliente = c; actualizarPie(); })
		: null;

	const dialogo = el('dialog', {
		class: 'm-0 h-dvh max-h-dvh w-full max-w-none bg-white p-0 backdrop:bg-slate-900/50 sm:m-auto sm:h-[calc(100dvh-2rem)] sm:max-w-2xl sm:rounded-2xl sm:shadow-xl',
		'aria-label': esSalida ? 'Vender varios productos' : 'Entrada de varios productos',
	}, el('div', 'flex h-full flex-col',
		el('div', 'space-y-3 border-b border-slate-200 p-4',
			el('div', 'flex items-start justify-between gap-3',
				el('div', null,
					el('h2', 'text-lg font-semibold text-slate-900', esSalida ? 'Vender varios productos' : 'Entrada de varios productos'),
					el('p', 'text-sm text-slate-500', 'Toque «+» una vez por unidad o escriba la cantidad exacta.')),
				cerrar),
			selectorCliente?.nodo,
			buscador,
			categoria.nodo,
			el('label', 'inline-flex items-center gap-2 text-sm text-slate-700', verElegidos, etiquetaElegidos)),
		el('div', 'min-h-0 flex-1 overflow-y-auto px-4', lista),
		el('div', 'space-y-2 border-t border-slate-200 bg-slate-50 p-4',
			motivo,
			resumen,
			recompra,
			error,
			el('div', 'flex justify-end gap-2', vaciar, guardar))));

	/** Rows currently on screen, so a tap updates one row without rebuilding (and losing focus). */
	const filas = new Map();

	function cantidadDe(id) {
		return cantidades.get(id) ?? 0;
	}

	function fijar(id, cantidad) {
		if (cantidad > 0) {
			cantidades.set(id, cantidad);
		} else {
			cantidades.delete(id);
		}
		filas.get(id)?.actualizar();
		actualizarPie();
	}

	function fila(p) {
		const menos = el('button', {
			type: 'button', 'aria-label': `Quitar una unidad de ${p.nombre}`,
			class: 'h-11 w-11 rounded-lg bg-slate-100 text-xl font-semibold text-slate-700 hover:bg-slate-200 disabled:opacity-30',
		}, '−');
		const campo = el('input', {
			type: 'number', inputmode: 'numeric', min: 0, max: MAXIMO_CANTIDAD, step: 1, placeholder: '0',
			'aria-label': `Cantidad de ${p.nombre}`,
			class: 'h-11 w-16 rounded-lg border border-slate-300 text-center text-base font-semibold focus:border-marca-600 focus:outline-none focus:ring-2 focus:ring-marca-600/30',
		});
		const mas = el('button', {
			type: 'button', 'aria-label': `Añadir una unidad de ${p.nombre}`,
			class: `h-11 w-11 rounded-lg text-xl font-semibold text-white disabled:opacity-30 ${esSalida ? 'bg-slate-800 hover:bg-slate-900' : 'bg-marca-700 hover:bg-marca-800'}`,
		}, '+');
		const quitar = el('button', {
			type: 'button', class: 'text-xs font-medium text-red-700 hover:underline',
		}, 'Quitar');
		const aviso = el('p', 'text-xs text-red-700');
		const stock = el('span', null);
		const nodo = el('li', 'flex flex-wrap items-center gap-3 py-3',
			miniatura(p),
			el('div', 'min-w-0 flex-1',
				el('p', 'font-medium text-slate-900', p.nombre),
				el('p', 'text-xs text-slate-500', p.codigoSku, p.presentacion ? ` · ${p.presentacion}` : '', ' · ', stock),
				aviso),
			el('div', 'flex items-center gap-1.5', quitar, menos, campo, mas));

		function actualizar() {
			const n = cantidadDe(p.id);
			const resultado = p.stockActual + (esSalida ? -n : n);
			const noAlcanza = esSalida && n > p.stockActual;
			if (document.activeElement !== campo) {
				campo.value = n > 0 ? String(n) : '';
			}
			stock.textContent = n > 0 ? `Stock: ${p.stockActual} → ${resultado}` : `Stock: ${p.stockActual}`;
			stock.className = noAlcanza ? 'font-semibold text-red-700' : '';
			aviso.textContent = noAlcanza ? `No alcanza: solo hay ${p.stockActual}.` : '';
			menos.disabled = n === 0;
			mas.disabled = n >= (esSalida ? p.stockActual : MAXIMO_CANTIDAD);
			quitar.hidden = n === 0;
			nodo.classList.toggle('bg-marca-50', n > 0 && !noAlcanza);
			nodo.classList.toggle('bg-red-50', noAlcanza);
		}

		mas.addEventListener('click', () => fijar(p.id, cantidadDe(p.id) + 1));
		menos.addEventListener('click', () => fijar(p.id, cantidadDe(p.id) - 1));
		quitar.addEventListener('click', () => fijar(p.id, 0));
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
			filas.set(p.id, f);
			return f.nodo;
		}));
	}

	function actualizarPie() {
		const lineas = lineasDelPedido(cantidades);
		const unidades = lineas.reduce((total, l) => total + l.cantidad, 0);
		const faltan = esSalida
			? lineas.filter((l) => l.cantidad > (productos.get(l.productoId)?.stockActual ?? 0))
			: [];

		resumen.replaceChildren(lineas.length === 0
			? 'Ningún producto elegido.'
			: el('span', null, el('b', null, lineas.length), lineas.length === 1 ? ' producto · ' : ' productos · ',
				el('b', null, unidades), unidades === 1 ? ' unidad' : ' unidades'));
		if (faltan.length > 0) {
			resumen.append(el('span', 'block text-red-700',
				faltan.length === 1 ? 'Un producto no tiene stock suficiente.' : `${faltan.length} productos no tienen stock suficiente.`));
		}
		if (lineas.length > MAXIMO_LINEAS) {
			resumen.append(el('span', 'block text-red-700', `Máximo ${MAXIMO_LINEAS} productos por vez.`));
		}

		recompra.textContent = esSalida && cliente && lineas.length > 0
			? `Próxima recompra de ${cliente.nombre}: ${fechaCorta(sumarDias(hoyHonduras(), cliente.frecuenciaRecompraDias))} (en ${cliente.frecuenciaRecompraDias} días).`
			: '';
		recompra.hidden = !recompra.textContent;

		etiquetaElegidos.textContent = `Ver solo los elegidos (${lineas.length})`;
		vaciar.disabled = lineas.length === 0;
		guardar.textContent = `${esSalida ? 'Vender' : 'Registrar entrada'}${lineas.length > 0 ? ` (${lineas.length})` : ''}`;
		guardar.disabled = lineas.length === 0 || faltan.length > 0 || lineas.length > MAXIMO_LINEAS;
	}

	/** (Re)loads stock from the server; quantities already chosen are kept. */
	async function cargarProductos() {
		const lista = await api('/api/productos');
		productos.clear();
		for (const p of lista) {
			productos.set(p.id, p);
		}
		// a product that disappeared (deactivated meanwhile) leaves the order
		for (const id of [...cantidades.keys()]) {
			if (!productos.has(id)) {
				cantidades.delete(id);
			}
		}
		pintarLista();
		actualizarPie();
	}

	let espera = null;
	buscador.addEventListener('input', () => {
		clearTimeout(espera);
		espera = setTimeout(pintarLista, 150);
	});
	buscador.addEventListener('keydown', (evento) => {
		if (evento.key === 'Enter') {
			evento.preventDefault();
		}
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
		const venta = selectorCliente ? await selectorCliente.prepararVenta() : { clienteNuevo: null };
		if (!venta) {
			guardar.disabled = false;
			return;
		}
		try {
			await api('/api/inventario/pedidos', {
				method: 'POST',
				body: {
					tipoMovimiento: tipo,
					clienteId: cliente?.id ?? null,
					clienteNuevo: venta.clienteNuevo,
					motivo: motivo.value.trim() || null,
					lineas,
				},
			});
			cantidades.clear();
			dialogo.close();
			const unidades = lineas.reduce((total, l) => total + l.cantidad, 0);
			const que = `${lineas.length} ${lineas.length === 1 ? 'producto' : 'productos'}, ${unidades} ${unidades === 1 ? 'unidad' : 'unidades'}`;
			avisar(esSalida
				? `Venta registrada${cliente ? ` a ${cliente.nombre}` : ''}: ${que}.`
				: `Entrada registrada: ${que}.`);
			alTerminar();
		} catch (e) {
			error.textContent = `${e.message} No se guardó nada: corrija y vuelva a intentarlo.`;
			error.hidden = false;
			// someone else may have sold meanwhile: show the stock as it is now
			try {
				await cargarProductos();
			} catch {
				actualizarPie();
			}
		}
	});

	document.body.append(dialogo);
	lista.replaceChildren(el('li', 'py-8 text-center text-sm text-slate-500', 'Cargando productos…'));
	actualizarPie();
	dialogo.showModal();
	buscador.focus();
	cargarProductos().catch((e) => {
		lista.replaceChildren(el('li', { class: 'py-8 text-center text-sm text-red-700', role: 'alert' }, e.message));
	});
}
