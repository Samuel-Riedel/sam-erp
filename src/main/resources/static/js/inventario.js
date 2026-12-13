/**
 * Inventario: product list with search and low-stock alerts, plus the quick
 * "+ Entrada" / "− Salida" window with a preview of the resulting stock.
 *
 * The preview is only a help: the server checks the stock again inside a
 * locked transaction (business rule 2), so two phones selling at once can
 * never take the stock below zero.
 */

import { api } from './api.js';
import { avisar, el } from './dom.js';
import { fechaCorta, hoyHonduras, sumarDias } from './honduras.js';

const ESPERA_BUSQUEDA_MS = 250;

/** @param {HTMLElement} contenedor */
export function pintarInventario(contenedor) {
	const buscador = el('input', {
		type: 'search',
		placeholder: 'Buscar por nombre o PROD-0001',
		'aria-label': 'Buscar producto',
		class: 'w-full rounded-lg border border-slate-300 px-3 py-2.5 text-base focus:border-marca-600 focus:outline-none focus:ring-2 focus:ring-marca-600/30 sm:max-w-sm',
	});
	const soloBajo = el('input', { type: 'checkbox', class: 'h-4 w-4 accent-marca-700' });
	const lista = el('div', 'mt-4');

	contenedor.append(
		el('div', 'flex flex-col gap-3 sm:flex-row sm:items-center',
			buscador,
			el('label', 'inline-flex items-center gap-2 text-sm text-slate-700', soloBajo, 'Solo stock bajo')),
		lista);

	let peticion = 0;
	const cargar = async () => {
		const numero = ++peticion;
		const consulta = new URLSearchParams();
		if (buscador.value.trim()) {
			consulta.set('q', buscador.value.trim());
		}
		if (soloBajo.checked) {
			consulta.set('stockBajo', 'true');
		}
		try {
			const productos = await api(`/api/productos?${consulta}`);
			if (numero === peticion) { // ignore answers to older searches
				pintarLista(lista, productos, cargar);
			}
		} catch (error) {
			if (numero === peticion) {
				lista.replaceChildren(el('p', { class: 'rounded-xl bg-red-50 px-4 py-3 text-sm text-red-700', role: 'alert' },
					error.message));
			}
		}
	};

	let espera = null;
	buscador.addEventListener('input', () => {
		clearTimeout(espera);
		espera = setTimeout(cargar, ESPERA_BUSQUEDA_MS);
	});
	soloBajo.addEventListener('change', cargar);

	lista.append(el('p', 'text-sm text-slate-500', 'Cargando…'));
	cargar();
}

function pintarLista(lista, productos, recargar) {
	if (productos.length === 0) {
		lista.replaceChildren(el('p', 'rounded-xl bg-white px-4 py-6 text-center text-sm text-slate-500 ring-1 ring-slate-200',
			'No hay productos que coincidan.'));
		return;
	}
	const bajos = productos.filter((p) => p.stockBajo).length;
	lista.replaceChildren(
		bajos > 0 && el('p', 'mb-3 text-sm text-amber-800',
			bajos === 1 ? '1 producto con stock bajo.' : `${bajos} productos con stock bajo.`),
		el('ul', 'grid gap-3 lg:grid-cols-2', ...productos.map((p) => tarjetaProducto(p, recargar))));
}

function tarjetaProducto(p, recargar) {
	const entrada = el('button', {
		type: 'button',
		class: 'flex-1 rounded-lg bg-marca-700 px-3 py-2 text-sm font-semibold text-white hover:bg-marca-800 sm:flex-none',
	}, '+ Entrada');
	const salida = el('button', {
		type: 'button',
		class: 'flex-1 rounded-lg bg-slate-800 px-3 py-2 text-sm font-semibold text-white hover:bg-slate-900 disabled:cursor-not-allowed disabled:opacity-40 sm:flex-none',
		disabled: p.stockActual === 0,
		title: p.stockActual === 0 ? 'Sin stock' : null,
	}, '− Salida');
	entrada.addEventListener('click', () => abrirMovimiento(p, 'ENTRADA', recargar));
	salida.addEventListener('click', () => abrirMovimiento(p, 'SALIDA', recargar));

	return el('li', `rounded-2xl bg-white p-4 shadow-sm ring-1 ${p.stockBajo ? 'ring-amber-300' : 'ring-slate-200'}`,
		el('div', 'flex items-start justify-between gap-3',
			el('div', 'min-w-0',
				el('p', 'font-semibold text-slate-900', p.nombre),
				el('p', 'text-xs text-slate-500', p.codigoSku, p.presentacion ? ` · ${p.presentacion}` : '')),
			el('div', 'shrink-0 text-right',
				el('p', `text-2xl font-bold leading-none ${p.stockBajo ? 'text-amber-700' : 'text-slate-900'}`, p.stockActual),
				el('p', 'mt-1 text-xs text-slate-500', `mín. ${p.stockMinimo}`))),
		p.stockBajo && el('p', 'mt-2 inline-block rounded-full bg-amber-50 px-2.5 py-1 text-xs font-medium text-amber-800 ring-1 ring-amber-200',
			p.stockActual === 0 ? 'Sin stock' : 'Stock bajo'),
		el('div', 'mt-3 flex flex-wrap items-center gap-2',
			entrada, salida,
			el('a', { href: `#/kardex?producto=${encodeURIComponent(p.id)}`, class: 'px-2 py-2 text-sm font-medium text-marca-700 hover:underline' },
				'Ver kardex')));
}

// --- entry / exit window ------------------------------------------------------

const CLASE_CAMPO = 'mt-1 block w-full rounded-lg border border-slate-300 px-3 py-2.5 text-base focus:border-marca-600 focus:outline-none focus:ring-2 focus:ring-marca-600/30';

/**
 * Opens the window to record an ENTRADA or a SALIDA of {@code producto}.
 * On success it closes, shows a notice and calls {@code alTerminar}.
 */
function abrirMovimiento(producto, tipo, alTerminar) {
	const esSalida = tipo === 'SALIDA';
	let cliente = null;

	const cantidad = el('input', {
		type: 'number', inputmode: 'numeric', min: 1, max: 1000000, step: 1, required: true,
		id: 'mov-cantidad', class: CLASE_CAMPO,
	});
	const motivo = el('input', {
		type: 'text', maxlength: 255, id: 'mov-motivo', class: CLASE_CAMPO,
		placeholder: esSalida ? 'Ej.: Venta' : 'Ej.: Compra a proveedor',
	});
	const vistaPrevia = el('div', { class: 'rounded-xl bg-slate-50 px-4 py-3 text-sm', 'aria-live': 'polite' });
	const error = el('p', { class: 'rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700', role: 'alert', hidden: true });
	const guardar = el('button', {
		type: 'submit',
		class: `rounded-lg px-4 py-2.5 text-sm font-semibold text-white disabled:opacity-50 ${esSalida ? 'bg-slate-800 hover:bg-slate-900' : 'bg-marca-700 hover:bg-marca-800'}`,
	}, esSalida ? 'Registrar salida' : 'Registrar entrada');
	const cancelar = el('button', {
		type: 'button', class: 'rounded-lg px-4 py-2.5 text-sm font-medium text-slate-600 hover:bg-slate-100',
	}, 'Cancelar');

	const selectorCliente = esSalida ? crearSelectorCliente((c) => { cliente = c; actualizar(); }) : null;

	const formulario = el('form', { class: 'space-y-4 p-5', novalidate: true },
		el('div', null,
			el('h2', 'text-lg font-semibold text-slate-900', esSalida ? '− Salida' : '+ Entrada'),
			el('p', 'text-sm text-slate-600', producto.nombre, ' ',
				el('span', 'text-slate-400', `(${producto.codigoSku}${producto.presentacion ? ` · ${producto.presentacion}` : ''})`))),
		el('div', null, el('label', { for: 'mov-cantidad', class: 'block text-sm font-medium text-slate-700' }, 'Cantidad'), cantidad),
		selectorCliente?.nodo,
		el('div', null,
			el('label', { for: 'mov-motivo', class: 'block text-sm font-medium text-slate-700' },
				'Motivo ', el('span', 'font-normal text-slate-400', '(opcional)')),
			motivo),
		vistaPrevia,
		error,
		el('div', 'flex justify-end gap-2', cancelar, guardar));

	const dialogo = el('dialog', {
		class: 'm-auto w-[calc(100%-2rem)] max-w-md rounded-2xl bg-white p-0 shadow-xl backdrop:bg-slate-900/50',
		'aria-label': `${esSalida ? 'Salida' : 'Entrada'} de ${producto.nombre}`,
	}, formulario);

	function actualizar() {
		const n = Number.parseInt(cantidad.value, 10);
		const valida = Number.isInteger(n) && n >= 1 && n <= 1_000_000;
		const resultado = valida ? producto.stockActual + (esSalida ? -n : n) : null;
		const sinStock = esSalida && resultado !== null && resultado < 0;

		const lineas = [el('p', null, 'Stock: ',
			el('b', null, producto.stockActual), ' → ',
			el('b', sinStock ? 'text-red-700' : 'text-slate-900', resultado ?? '…'))];
		if (sinStock) {
			lineas.push(el('p', 'mt-1 text-red-700', `No alcanza: solo hay ${producto.stockActual} en stock.`));
		} else if (resultado !== null && resultado <= producto.stockMinimo) {
			lineas.push(el('p', 'mt-1 text-amber-800', `Quedará en stock bajo (mínimo ${producto.stockMinimo}).`));
		}
		if (cliente) {
			const fecha = sumarDias(hoyHonduras(), cliente.frecuenciaRecompraDias);
			lineas.push(el('p', 'mt-1 text-slate-600',
				`Próxima recompra de ${cliente.nombre}: ${fechaCorta(fecha)} (en ${cliente.frecuenciaRecompraDias} días).`));
		}
		vistaPrevia.replaceChildren(...lineas);
		guardar.disabled = !valida || sinStock;
	}

	cantidad.addEventListener('input', actualizar);
	cancelar.addEventListener('click', () => dialogo.close());
	dialogo.addEventListener('close', () => dialogo.remove());

	formulario.addEventListener('submit', async (evento) => {
		evento.preventDefault();
		if (guardar.disabled) {
			return;
		}
		guardar.disabled = true;
		error.hidden = true;
		try {
			const movimiento = await api('/api/inventario/movimientos', {
				method: 'POST',
				body: {
					productoId: producto.id,
					clienteId: cliente?.id ?? null,
					tipoMovimiento: tipo,
					cantidad: Number.parseInt(cantidad.value, 10),
					motivo: motivo.value.trim() || null,
				},
			});
			dialogo.close();
			avisar(`${esSalida ? 'Salida' : 'Entrada'} registrada: ${movimiento.producto}. Stock: ${movimiento.stockResultante}.`);
			alTerminar();
		} catch (e) {
			error.textContent = e.message;
			error.hidden = false;
			guardar.disabled = false;
		}
	});

	document.body.append(dialogo);
	actualizar();
	dialogo.showModal();
	cantidad.focus();
}

/**
 * Optional customer for a SALIDA: type part of the name, phone or CLI code
 * and pick from the list. With a customer the sale starts their repurchase cycle.
 *
 * @param {(cliente: object|null) => void} alCambiar
 */
function crearSelectorCliente(alCambiar) {
	const buscador = el('input', {
		type: 'search', id: 'mov-cliente', autocomplete: 'off', class: CLASE_CAMPO,
		placeholder: 'Nombre, teléfono o CLI-0001',
	});
	const resultados = el('ul', 'mt-1 max-h-48 overflow-y-auto rounded-lg ring-1 ring-slate-200', );
	resultados.hidden = true;
	const elegido = el('div', 'mt-1 flex items-center justify-between gap-2 rounded-lg bg-marca-50 px-3 py-2 text-sm ring-1 ring-marca-100');
	elegido.hidden = true;

	const elegir = (cliente) => {
		resultados.hidden = true;
		if (cliente) {
			const quitar = el('button', { type: 'button', class: 'text-xs font-medium text-marca-700 hover:underline' }, 'Quitar');
			quitar.addEventListener('click', () => elegir(null));
			elegido.replaceChildren(
				el('span', 'min-w-0 truncate text-marca-900', el('b', null, cliente.nombre), ` (${cliente.codigoCliente})`),
				quitar);
		}
		elegido.hidden = !cliente;
		buscador.hidden = Boolean(cliente);
		buscador.value = '';
		alCambiar(cliente);
		if (!cliente) {
			buscador.focus();
		}
	};

	// Enter in the customer search must not submit the whole movement by mistake.
	buscador.addEventListener('keydown', (evento) => {
		if (evento.key === 'Enter') {
			evento.preventDefault();
		}
	});

	let espera = null;
	let peticion = 0;
	buscador.addEventListener('input', () => {
		clearTimeout(espera);
		const texto = buscador.value.trim();
		if (!texto) {
			resultados.hidden = true;
			return;
		}
		espera = setTimeout(async () => {
			const numero = ++peticion;
			let clientes;
			try {
				clientes = await api(`/api/clientes?q=${encodeURIComponent(texto)}`);
			} catch (error) {
				clientes = null;
				resultados.replaceChildren(el('li', 'px-3 py-2 text-sm text-red-700', error.message));
			}
			if (numero !== peticion) {
				return;
			}
			if (clientes) {
				resultados.replaceChildren(...(clientes.length === 0
					? [el('li', 'px-3 py-2 text-sm text-slate-500', 'Ningún cliente coincide.')]
					: clientes.slice(0, 8).map((c) => {
						const opcion = el('button', { type: 'button', class: 'block w-full px-3 py-2 text-left text-sm hover:bg-slate-50' },
							el('span', 'font-medium text-slate-900', c.nombre), ' ',
							el('span', 'text-xs text-slate-500', `${c.codigoCliente}${c.telefono ? ` · ${c.telefono}` : ''}`));
						opcion.addEventListener('click', () => elegir(c));
						return el('li', null, opcion);
					})));
			}
			resultados.hidden = false;
		}, ESPERA_BUSQUEDA_MS);
	});

	const nodo = el('div', null,
		el('label', { for: 'mov-cliente', class: 'block text-sm font-medium text-slate-700' },
			'Cliente ', el('span', 'font-normal text-slate-400', '(opcional: activa su recordatorio de recompra)')),
		buscador, elegido, resultados);
	return { nodo };
}
