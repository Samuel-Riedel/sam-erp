/**
 * Kardex: the permanent history of stock movements, newest first — who moved
 * what, how much, for which customer and when (Honduras time).
 *
 * Read-only on purpose (business rule 3): movements are never edited or
 * deleted; a mistake is fixed with an opposite movement.
 *
 * The filter and page live in the address (#/kardex?producto=3&pagina=2), so
 * the back button and the "Ver historial" links from Inventario work.
 */

import { api } from './api.js';
import { el } from './dom.js';
import { fechaCorta, fechaHora } from './honduras.js';

const TAMANO_PAGINA = 20;

/**
 * @param {HTMLElement} contenedor
 * @param {URLSearchParams} parametros producto (id) and pagina (from 1)
 */
export function pintarKardex(contenedor, parametros) {
	const productoId = enteroPositivo(parametros.get('producto'));
	const pagina = enteroPositivo(parametros.get('pagina')) ?? 1;

	const filtro = el('select', {
		'aria-label': 'Filtrar por producto',
		class: 'w-full rounded-lg border border-slate-300 bg-white px-3 py-2.5 text-base focus:border-marca-600 focus:outline-none focus:ring-2 focus:ring-marca-600/30 sm:max-w-sm',
	}, el('option', { value: '' }, 'Todos los productos'));
	filtro.addEventListener('change', () => irA(filtro.value || null, 1));

	const resultado = el('div', 'mt-4', el('p', 'text-sm text-slate-500', 'Cargando…'));

	contenedor.append(
		el('div', 'flex flex-col gap-2 sm:flex-row sm:items-center sm:justify-between',
			filtro,
			el('p', 'text-xs text-slate-500',
				'Kardex · registro permanente: los movimientos no se editan ni se borran.')),
		resultado);

	cargarProductos(filtro, productoId);
	cargarPagina(resultado, productoId, pagina);
}

function irA(productoId, pagina) {
	const consulta = new URLSearchParams();
	if (productoId) {
		consulta.set('producto', productoId);
	}
	if (pagina > 1) {
		consulta.set('pagina', pagina);
	}
	const texto = consulta.toString();
	location.hash = `#/kardex${texto ? `?${texto}` : ''}`;
}

async function cargarProductos(filtro, productoId) {
	try {
		// inactive products too: their history is still in the kardex
		const productos = await api('/api/productos?incluirInactivos=true');
		filtro.append(...productos.map((p) => el('option', { value: p.id },
			`${p.nombre} (${p.codigoSku})${p.activo ? '' : ' · desactivado'}`)));
		filtro.value = productoId ? String(productoId) : '';
	} catch {
		// the filter is optional: the history below still loads
	}
}

async function cargarPagina(resultado, productoId, pagina) {
	const consulta = new URLSearchParams({ pagina: pagina - 1, tamano: TAMANO_PAGINA });
	if (productoId) {
		consulta.set('productoId', productoId);
	}
	let datos;
	try {
		datos = await api(`/api/inventario/movimientos?${consulta}`);
	} catch (error) {
		resultado.replaceChildren(el('p', { class: 'rounded-xl bg-red-50 px-4 py-3 text-sm text-red-700', role: 'alert' },
			error.message));
		return;
	}

	if (datos.totalElementos === 0) {
		resultado.replaceChildren(el('p', 'rounded-xl bg-white px-4 py-6 text-center text-sm text-slate-500 ring-1 ring-slate-200',
			'Todavía no hay movimientos.'));
		return;
	}
	if (datos.contenido.length === 0) { // page past the end, e.g. an old link
		irA(productoId, datos.totalPaginas);
		return;
	}

	resultado.replaceChildren(
		tabla(datos.contenido),
		listaMovil(datos.contenido),
		paginacion(productoId, pagina, datos));
}

// --- desktop: table -----------------------------------------------------------

function tabla(movimientos) {
	const th = (texto, extra = '') => el('th', { scope: 'col', class: `px-3 py-2 text-left font-medium ${extra}` }, texto);
	return el('div', 'hidden overflow-x-auto rounded-2xl bg-white shadow-sm ring-1 ring-slate-200 md:block',
		el('table', 'min-w-full text-sm',
			el('thead', 'bg-slate-50 text-xs uppercase tracking-wide text-slate-500',
				el('tr', null,
					th('Fecha (Honduras)'), th('Tipo'), th('Producto'), th('Cantidad', 'text-right'),
					th('Cliente'), th('Registrado por'), th('Nota'))),
			el('tbody', 'divide-y divide-slate-100',
				...movimientos.map((m) => el('tr', 'align-top',
					el('td', 'whitespace-nowrap px-3 py-2 text-slate-600', fechaHora(m.fechaMovimiento)),
					el('td', 'px-3 py-2', etiquetaTipo(m)),
					el('td', 'px-3 py-2', el('span', 'text-slate-900', m.producto),
						el('span', 'block text-xs text-slate-500', m.codigoSku)),
					el('td', `whitespace-nowrap px-3 py-2 text-right font-semibold ${claseCantidad(m)}`, cantidadConSigno(m)),
					el('td', 'px-3 py-2 text-slate-700', textoCliente(m) ?? '—',
						recompra(m) && el('span', 'block text-xs text-slate-500', recompra(m))),
					el('td', 'px-3 py-2 text-slate-700', m.registradoPorNombre,
						el('span', 'block text-xs text-slate-500', m.registradoPor)),
					el('td', 'px-3 py-2 text-slate-600', m.motivo ?? '—'))))));
}

// --- phones: cards ------------------------------------------------------------

function listaMovil(movimientos) {
	return el('ul', 'space-y-3 md:hidden',
		...movimientos.map((m) => el('li', 'rounded-2xl bg-white p-4 shadow-sm ring-1 ring-slate-200',
			el('div', 'flex items-start justify-between gap-3',
				el('div', 'min-w-0',
					el('p', 'font-medium text-slate-900', m.producto),
					el('p', 'text-xs text-slate-500', m.codigoSku)),
				el('p', `shrink-0 text-lg font-bold ${claseCantidad(m)}`, cantidadConSigno(m))),
			el('div', 'mt-2 flex flex-wrap items-center gap-x-2 gap-y-1 text-xs text-slate-600',
				etiquetaTipo(m), fechaHora(m.fechaMovimiento), `· ${m.registradoPorNombre}`),
			textoCliente(m) && el('p', 'mt-1 text-sm text-slate-700', `Cliente: ${textoCliente(m)}`),
			recompra(m) && el('p', 'text-xs text-slate-500', recompra(m)),
			m.motivo && el('p', 'mt-1 text-sm text-slate-600', m.motivo))));
}

// --- shared pieces ------------------------------------------------------------

function etiquetaTipo(m) {
	const entrada = m.tipoMovimiento === 'ENTRADA';
	return el('span', `inline-block rounded-full px-2 py-0.5 text-xs font-medium ring-1 ${entrada
		? 'bg-marca-50 text-marca-800 ring-marca-100' : 'bg-slate-100 text-slate-700 ring-slate-200'}`,
	entrada ? 'Entrada' : 'Salida');
}

function cantidadConSigno(m) {
	return `${m.tipoMovimiento === 'ENTRADA' ? '+' : '−'}${m.cantidad}`;
}

function claseCantidad(m) {
	return m.tipoMovimiento === 'ENTRADA' ? 'text-marca-700' : 'text-slate-900';
}

function textoCliente(m) {
	return m.cliente ? `${m.cliente} (${m.codigoCliente})` : null;
}

function recompra(m) {
	if (!m.fechaProximaRecompra) {
		return null;
	}
	return `Recompra ${fechaCorta(m.fechaProximaRecompra)} · ${m.alertaRecompraAtendida ? 'cerrada' : 'pendiente'}`;
}

function paginacion(productoId, pagina, datos) {
	const boton = (texto, destino, activo) => {
		const b = el('button', {
			type: 'button',
			class: 'rounded-lg bg-white px-3 py-2 text-sm font-medium text-slate-700 ring-1 ring-slate-200 hover:bg-slate-50 disabled:opacity-40',
			disabled: !activo,
		}, texto);
		b.addEventListener('click', () => irA(productoId, destino));
		return b;
	};
	return el('nav', { class: 'mt-4 flex items-center justify-between gap-2', 'aria-label': 'Páginas del historial' },
		boton('← Anterior', pagina - 1, pagina > 1),
		el('p', 'text-sm text-slate-600',
			`Página ${pagina} de ${datos.totalPaginas} · ${datos.totalElementos} movimientos`),
		boton('Siguiente →', pagina + 1, pagina < datos.totalPaginas));
}

function enteroPositivo(valor) {
	const n = Number.parseInt(valor ?? '', 10);
	return Number.isInteger(n) && n > 0 ? n : null;
}
