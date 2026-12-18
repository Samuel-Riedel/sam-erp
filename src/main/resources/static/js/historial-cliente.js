/**
 * A customer's purchase history ("Compras" button on the Clientes screen):
 * everything they bought, newest first, read from the kardex
 * (GET /api/inventario/movimientos?clienteId=...). Read-only, like the kardex.
 *
 * Products saved together (one "Vender varios" sale) share the exact same
 * moment in the database, so they are shown together as one purchase.
 */

import { api } from './api.js';
import { el } from './dom.js';
import { fechaCorta, fechaHora } from './honduras.js';

const TAMANO_PAGINA = 50;

/**
 * Groups kardex lines (already newest first) into purchases: consecutive lines
 * with the same moment belong to the same sale.
 *
 * @returns {{fechaMovimiento: string, lineas: object[]}[]}
 */
export function agruparCompras(movimientos) {
	const grupos = [];
	for (const m of movimientos) {
		const ultimo = grupos.at(-1);
		if (ultimo && ultimo.fechaMovimiento === m.fechaMovimiento) {
			ultimo.lineas.push(m);
		} else {
			grupos.push({ fechaMovimiento: m.fechaMovimiento, lineas: [m] });
		}
	}
	return grupos;
}

/** Opens the history window of {@code cliente} (as the customers list sends it). */
export function abrirHistorialCliente(cliente) {
	const movimientos = [];
	let pagina = 0;
	let total = 0;

	const resumen = el('p', 'text-sm text-slate-600');
	const lista = el('ol', 'space-y-3');
	const estado = el('p', { class: 'py-6 text-center text-sm text-slate-500', 'aria-live': 'polite' }, 'Cargando compras…');
	const verMas = el('button', {
		type: 'button',
		class: 'mx-auto block rounded-lg px-4 py-2.5 text-sm font-medium text-marca-700 ring-1 ring-marca-600 hover:bg-marca-50 disabled:opacity-50',
	}, 'Ver compras más antiguas');
	verMas.hidden = true;
	const cerrar = el('button', {
		type: 'button', 'aria-label': 'Cerrar',
		class: 'rounded-lg px-3 py-1.5 text-xl leading-none text-slate-500 hover:bg-slate-100',
	}, '×');

	const dialogo = el('dialog', {
		class: 'm-0 h-dvh max-h-dvh w-full max-w-none bg-white p-0 backdrop:bg-slate-900/50 sm:m-auto sm:h-auto sm:max-h-[calc(100dvh-2rem)] sm:max-w-2xl sm:rounded-2xl sm:shadow-xl',
		'aria-label': `Compras de ${cliente.nombre}`,
	}, el('div', 'flex h-full max-h-[inherit] flex-col',
		el('div', 'flex items-start justify-between gap-3 border-b border-slate-200 p-4',
			el('div', 'min-w-0',
				el('h2', 'text-lg font-semibold text-slate-900', `Compras de ${cliente.nombre}`),
				el('p', 'text-xs text-slate-500', cliente.codigoCliente,
					` · recompra cada ${cliente.frecuenciaRecompraDias} ${cliente.frecuenciaRecompraDias === 1 ? 'día' : 'días'}`),
				resumen),
			cerrar),
		el('div', 'min-h-0 flex-1 space-y-3 overflow-y-auto bg-slate-50 p-4', lista, estado, verMas)));

	function pintar() {
		const grupos = agruparCompras(movimientos);
		lista.replaceChildren(...grupos.map(tarjetaCompra));
		if (total === 0) {
			resumen.textContent = '';
			estado.textContent = 'Este cliente todavía no tiene compras registradas.';
			estado.hidden = false;
		} else {
			const ultima = movimientos[0].fechaMovimiento;
			resumen.textContent = `Última compra: ${fechaCorta(ultima.slice(0, 10))} · ${total} ${total === 1 ? 'producto registrado' : 'productos registrados'}`;
			estado.hidden = true;
		}
		verMas.hidden = movimientos.length >= total;
	}

	async function cargarPagina() {
		verMas.disabled = true;
		try {
			const consulta = new URLSearchParams({ clienteId: cliente.id, pagina, tamano: TAMANO_PAGINA });
			const datos = await api(`/api/inventario/movimientos?${consulta}`);
			movimientos.push(...datos.contenido);
			total = datos.totalElementos;
			pagina += 1;
			pintar();
		} catch (error) {
			estado.textContent = error.message;
			estado.className = 'rounded-xl bg-red-50 px-4 py-3 text-sm text-red-700';
			estado.hidden = false;
		} finally {
			verMas.disabled = false;
		}
	}

	verMas.addEventListener('click', cargarPagina);
	cerrar.addEventListener('click', () => dialogo.close());
	dialogo.addEventListener('click', (evento) => { if (evento.target === dialogo) dialogo.close(); });
	dialogo.addEventListener('close', () => dialogo.remove());

	document.body.append(dialogo);
	dialogo.showModal();
	cerrar.focus();
	cargarPagina();
}

/** One purchase: when, who recorded it, and each product with its quantity. */
function tarjetaCompra(grupo) {
	const unidades = grupo.lineas.reduce((suma, m) => suma + (m.tipoMovimiento === 'SALIDA' ? m.cantidad : 0), 0);
	const motivos = [...new Set(grupo.lineas.map((m) => m.motivo).filter(Boolean))];
	const quien = grupo.lineas[0].registradoPorNombre;
	const recompra = grupo.lineas.find((m) => m.fechaProximaRecompra)?.fechaProximaRecompra;

	return el('li', 'rounded-2xl bg-white p-4 shadow-sm ring-1 ring-slate-200',
		el('div', 'flex flex-wrap items-baseline justify-between gap-x-3 gap-y-1',
			el('p', 'font-semibold text-slate-900', fechaHora(grupo.fechaMovimiento)),
			el('p', 'text-xs text-slate-500', `Registró: ${quien}`)),
		el('ul', 'mt-2 divide-y divide-slate-100',
			...grupo.lineas.map((m) => {
				const esDevolucion = m.tipoMovimiento === 'ENTRADA';
				return el('li', 'flex items-baseline justify-between gap-3 py-1.5 text-sm',
					el('span', 'min-w-0',
						el('span', 'text-slate-900', m.producto),
						el('span', 'whitespace-nowrap text-xs text-slate-500', ` · ${m.codigoSku}`),
						esDevolucion && el('span', 'ml-1 rounded-full bg-emerald-50 px-2 py-0.5 text-xs text-emerald-800 ring-1 ring-emerald-200', 'Entrada')),
					el('span', `shrink-0 font-semibold ${esDevolucion ? 'text-emerald-700' : 'text-slate-900'}`,
						`${esDevolucion ? '+' : '×'} ${m.cantidad}`));
			})),
		el('p', 'mt-2 text-xs text-slate-500',
			grupo.lineas.length > 1 ? `${grupo.lineas.length} productos · ${unidades} unidades` : null,
			grupo.lineas.length > 1 && recompra ? ' · ' : null,
			recompra ? `próxima recompra: ${fechaCorta(recompra)}` : null),
		motivos.length > 0 && el('p', 'mt-1 text-xs text-slate-600', `Motivo: ${motivos.join(' / ')}`));
}
