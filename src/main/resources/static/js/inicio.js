/**
 * Inicio: quick actions, the pulse of the day ("Ventas hoy", "Stock bajo") and
 * the "Clientes por contactar" panel.
 *
 * The panel lists the customers whose repurchase date is overdue, today, or
 * within the next days (GET /api/inventario/recompras-pendientes, already sorted
 * most urgent first). "Venderle" opens "Nueva venta" already filled in; there
 * are also WhatsApp / call links and "Marcar contactado"
 * (PATCH /api/inventario/recompras/{id}/atender).
 */

import { ApiError, api } from './api.js';
import { confirmar, el } from './dom.js';
import { fechaCorta, fechaLarga, hoyHonduras } from './honduras.js';
import { estadoStock } from './inventario.js';
import { abrirPedido } from './pedido.js';
import { PESTANA_WHATSAPP, enlaceWhatsApp, numeroInternacional } from './telefono.js';

const ESTILO_ESTADO = {
	VENCIDA: 'bg-red-50 text-red-700 ring-red-200',
	HOY: 'bg-amber-50 text-amber-800 ring-amber-200',
	PROXIMA: 'bg-sky-50 text-sky-800 ring-sky-200',
};

const ACCION = 'flex min-h-28 flex-col items-center justify-center gap-1 rounded-2xl p-3 text-center text-sm font-semibold shadow-sm';
const PULSO = 'flex min-h-28 flex-col items-center justify-center rounded-2xl bg-white p-3 text-center shadow-sm ring-1 ring-slate-200 hover:bg-slate-50';

/**
 * @param {HTMLElement} contenedor
 * @param {{nombre: string}} usuario the logged-in account
 */
export function pintarInicio(contenedor, usuario) {
	const nombre = usuario.nombre.split(/[\s(]/)[0] || usuario.nombre;
	const signo = () => el('span', { class: 'text-3xl font-light leading-none', 'aria-hidden': 'true' }, '+');

	const vender = el('a', { href: '#/vender', class: `${ACCION} bg-marca-700 text-white hover:bg-marca-800` },
		signo(), 'Nueva venta');
	const recibir = el('button', { type: 'button', class: `${ACCION} bg-white text-marca-700 ring-1 ring-marca-600 hover:bg-marca-50` },
		signo(), 'Recibir stock');

	const cifra = (color) => el('span', `text-3xl font-bold leading-none ${color}`, '…');
	const ventas = cifra('text-slate-900');
	const bajos = cifra('text-slate-900');
	const agotados = el('span', { class: 'mt-1 text-xs font-medium text-red-700', hidden: true });
	const tarjetaStock = el('a', { href: '#/inventario?filtro=bajo', class: PULSO },
		bajos, el('span', 'mt-1 text-sm text-slate-500', 'Stock bajo'), agotados);

	contenedor.append(
		el('h2', 'text-2xl font-bold text-slate-900', `Hola, ${nombre}`),
		el('p', 'mb-4 text-sm text-slate-500', `${fechaLarga().split(/[\s,]/)[0]} · Honduras`),
		// Two by two on phones; one row of four on wide screens.
		el('div', 'grid grid-cols-2 gap-3 lg:grid-cols-4',
			vender,
			recibir,
			el('a', { href: '#/resumen', class: PULSO }, ventas, el('span', 'mt-1 text-sm text-slate-500', 'Ventas hoy')),
			tarjetaStock));

	const cargarVentas = async () => {
		try {
			const hoy = hoyHonduras();
			ventas.textContent = String((await api(`/api/inventario/ventas/resumen?desde=${hoy}&hasta=${hoy}`)).totalVentas);
		} catch {
			ventas.textContent = '—';
		}
	};
	const cargarStock = async () => {
		try {
			// Same rule as the counters of Inventario.
			const productos = await api('/api/productos');
			const bajo = productos.filter((p) => estadoStock(p) === 'bajo').length;
			const sin = productos.filter((p) => estadoStock(p) === 'agotado').length;
			bajos.textContent = String(bajo);
			bajos.classList.toggle('text-amber-600', bajo > 0);
			bajos.classList.toggle('text-slate-900', bajo === 0);
			agotados.textContent = `· ${sin} ${sin === 1 ? 'agotado' : 'agotados'}`;
			agotados.hidden = sin === 0;
			tarjetaStock.href = `#/inventario?filtro=${bajo === 0 && sin > 0 ? 'agotados' : 'bajo'}`;
		} catch {
			bajos.textContent = '—';
		}
	};
	recibir.addEventListener('click', () => abrirPedido(cargarStock));
	cargarVentas();
	cargarStock();

	pintarPanelRecompras(contenedor);
}

function pintarPanelRecompras(contenedor) {
	const total = el('span', { class: 'rounded-full bg-amber-50 px-2.5 py-1 text-xs font-semibold text-amber-800 ring-1 ring-amber-200', hidden: true });
	const lista = el('div', 'mt-3', el('p', 'text-sm text-slate-500', 'Cargando…'));

	contenedor.append(el('section', { class: 'mt-6', 'aria-labelledby': 'titulo-recompras' },
		el('div', 'flex items-center justify-between gap-2',
			el('h3', { id: 'titulo-recompras', class: 'text-lg font-semibold text-slate-900' }, 'Clientes por contactar'),
			total),
		lista));
	cargar(total, lista);
}

async function cargar(total, lista) {
	let recompras;
	try {
		recompras = await api('/api/inventario/recompras-pendientes');
	} catch (error) {
		total.hidden = true;
		lista.replaceChildren(mensajeError(error.message, () => {
			lista.replaceChildren(el('p', 'text-sm text-slate-500', 'Cargando…'));
			cargar(total, lista);
		}));
		return;
	}
	if (!lista.isConnected) {
		return; // the user moved to another screen meanwhile
	}

	total.textContent = String(recompras.length);
	total.hidden = recompras.length === 0;
	if (recompras.length === 0) {
		lista.replaceChildren(el('p', 'rounded-2xl bg-white px-4 py-6 text-center text-sm text-slate-500 ring-1 ring-slate-200',
			'No hay clientes por contactar. ¡Todo al día!'));
		return;
	}
	lista.replaceChildren(el('ul', 'grid gap-3 lg:grid-cols-2',
		...recompras.map((r) => tarjetaRecompra(r, () => cargar(total, lista)))));
}

/** One customer + product to follow up. */
function tarjetaRecompra(r, recargar) {
	const error = el('p', { class: 'mt-2 text-sm text-red-700', role: 'alert', hidden: true });
	const numero = numeroInternacional(r.telefono);
	const venderle = el('a', {
		class: `${CLASE_BOTON} bg-marca-700 text-white hover:bg-marca-800`,
		href: `#/vender?${new URLSearchParams({ cliente: r.clienteId, producto: r.productoId, cantidad: r.cantidad })}`,
	}, 'Venderle');

	return el('li', 'flex min-w-0 flex-col rounded-2xl bg-white p-4 shadow-sm ring-1 ring-slate-200',
		el('div', 'flex items-start justify-between gap-3',
			el('div', 'min-w-0',
				el('p', 'break-words font-semibold text-slate-900',
					r.cliente, ' ', el('span', 'text-xs font-normal text-slate-500', `(${r.codigoCliente})`)),
				el('p', 'mt-0.5 text-sm text-slate-700',
					`${r.cantidad} × ${r.producto}`, r.presentacion ? ` · ${r.presentacion}` : ''),
				el('p', 'mt-0.5 text-xs text-slate-500',
					`Compró ${haceDias(r.diasDesdeCompra)} (${fechaCorta(r.fechaCompra)})`)),
			el('span', `shrink-0 rounded-full px-2.5 py-1 text-xs font-medium ring-1 ${ESTILO_ESTADO[r.estado]}`,
				textoEstado(r))),
		el('div', 'mt-auto flex gap-2 pt-3', numero && enlaceMensaje(r, numero), venderle),
		el('div', 'mt-1 flex flex-wrap items-center justify-between gap-x-3',
			numero
				? el('a', { class: `${CLASE_SUAVE} text-slate-600`, href: `tel:+${numero}` }, 'Llamar')
				: el('span', 'py-2 text-xs text-slate-500', 'Sin teléfono registrado'),
			botonContactado(r, error, recargar)),
		error);
}

function textoEstado(r) {
	if (r.estado === 'VENCIDA') {
		return `Atrasado ${dias(-r.diasRestantes)}`;
	}
	if (r.estado === 'HOY') {
		return 'Le toca hoy';
	}
	return r.diasRestantes === 1 ? 'Mañana' : `En ${dias(r.diasRestantes)}`;
}

function haceDias(n) {
	if (n === 0) {
		return 'hoy';
	}
	return n === 1 ? 'ayer' : `hace ${n} días`;
}

function dias(n) {
	return n === 1 ? '1 día' : `${n} días`;
}

// --- WhatsApp ----------------------------------------------------------------

const CLASE_BOTON = 'inline-flex min-h-11 flex-1 items-center justify-center rounded-xl px-3 text-sm font-semibold';
const CLASE_SUAVE = 'inline-flex min-h-10 items-center text-sm font-medium hover:underline';

function enlaceMensaje(r, numero) {
	const mensaje = `Hola ${r.cliente}, ¿cómo está? Le escribimos para saber si desea pedir de nuevo `
		+ `${r.producto}${r.presentacion ? ` (${r.presentacion})` : ''}.`;
	return el('a', {
		class: `${CLASE_BOTON} bg-green-600 text-white hover:bg-green-700`,
		href: enlaceWhatsApp(numero, mensaje),
		target: PESTANA_WHATSAPP,
		rel: 'noopener noreferrer',
	}, 'WhatsApp');
}

// --- "Marcar contactado" ------------------------------------------------------

/**
 * Asks in a small window first: a stray tap on a phone must not close a
 * reminder.
 */
function botonContactado(r, error, recargar) {
	const TEXTO = 'Marcar contactado';
	const boton = el('button', {
		type: 'button',
		class: `${CLASE_SUAVE} text-marca-700 disabled:opacity-60`,
	}, TEXTO);

	boton.addEventListener('click', async () => {
		const seguro = await confirmar(`¿Ya contactó a ${r.cliente}?`,
			`El recordatorio de ${r.producto} saldrá de "Clientes por contactar". `
				+ 'Cuando le registre otra venta, se creará un recordatorio nuevo.',
			'Sí, ya lo contacté');
		if (!seguro) {
			return;
		}
		boton.disabled = true;
		boton.textContent = 'Guardando…';
		error.hidden = true;
		try {
			await api(`/api/inventario/recompras/${encodeURIComponent(r.movimientoId)}/atender`, { method: 'PATCH' });
			recargar();
		} catch (e) {
			boton.disabled = false;
			boton.textContent = TEXTO;
			if (!(e instanceof ApiError && e.status === 401)) {
				error.textContent = e.message;
				error.hidden = false;
			}
		}
	});
	return boton;
}

function mensajeError(texto, reintentar) {
	const boton = el('button', {
		type: 'button',
		class: 'mt-2 rounded-lg bg-white px-3 py-1.5 text-sm font-medium text-red-700 ring-1 ring-red-200 hover:bg-red-50',
	}, 'Reintentar');
	boton.addEventListener('click', reintentar);
	return el('div', { class: 'rounded-xl bg-red-50 px-4 py-3 text-sm text-red-700', role: 'alert' },
		el('p', null, texto), boton);
}
