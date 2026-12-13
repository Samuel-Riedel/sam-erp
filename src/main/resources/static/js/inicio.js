/**
 * Inicio: the "Clientes por contactar / Posibles recompras" panel.
 *
 * Lists the customers whose repurchase date is overdue, today, or within the
 * next days (GET /api/inventario/recompras-pendientes, already sorted most
 * urgent first), with one-tap WhatsApp / call links and a "Marcar
 * contactado" button (PATCH /api/inventario/recompras/{id}/atender).
 */

import { ApiError, api } from './api.js';
import { el } from './dom.js';
import { fechaCorta } from './honduras.js';

/** Honduras country code, added to 8-digit local numbers for WhatsApp and calls. */
const PREFIJO_HONDURAS = '504';

/** How long the "Marcar contactado" button waits for the second, confirming tap. */
const MS_CONFIRMAR = 4000;

const ESTILO_ESTADO = {
	VENCIDA: 'bg-red-50 text-red-700 ring-red-200',
	HOY: 'bg-amber-50 text-amber-800 ring-amber-200',
	PROXIMA: 'bg-sky-50 text-sky-800 ring-sky-200',
};

/**
 * Draws the panel into {@code contenedor} and loads it.
 *
 * @param {HTMLElement} contenedor
 */
export function pintarPanelRecompras(contenedor) {
	const resumen = el('div', 'flex flex-wrap gap-2 text-xs font-medium');
	const lista = el('div', 'mt-4', el('p', 'text-sm text-slate-500', 'Cargando…'));

	const panel = el('section', {
		class: 'rounded-2xl bg-white p-4 shadow-sm ring-1 ring-slate-200 md:p-6',
		'aria-labelledby': 'titulo-recompras',
	},
	el('div', 'flex flex-wrap items-start justify-between gap-2',
		el('div', null,
			el('h3', { id: 'titulo-recompras', class: 'text-lg font-semibold text-slate-900' },
				'Clientes por contactar'),
			el('p', 'text-sm text-slate-500', 'Recompras atrasadas y de los próximos días.')),
		resumen),
	lista);

	contenedor.append(panel);
	cargar(resumen, lista);
}

async function cargar(resumen, lista) {
	let recompras;
	try {
		recompras = await api('/api/inventario/recompras-pendientes');
	} catch (error) {
		resumen.replaceChildren();
		lista.replaceChildren(mensajeError(error.message, () => {
			lista.replaceChildren(el('p', 'text-sm text-slate-500', 'Cargando…'));
			cargar(resumen, lista);
		}));
		return;
	}
	if (!lista.isConnected) {
		return; // the user moved to another screen meanwhile
	}

	pintarResumen(resumen, recompras);
	if (recompras.length === 0) {
		lista.replaceChildren(el('p', 'rounded-xl bg-slate-50 px-4 py-6 text-center text-sm text-slate-500',
			'No hay clientes por contactar. ¡Todo al día!'));
		return;
	}
	lista.replaceChildren(el('ul', 'divide-y divide-slate-100',
		...recompras.map((r) => filaRecompra(r, () => cargar(resumen, lista)))));
}

function pintarResumen(resumen, recompras) {
	const contar = (estado) => recompras.filter((r) => r.estado === estado).length;
	const chips = [
		['VENCIDA', contar('VENCIDA'), 'atrasado', 'atrasados'],
		['HOY', contar('HOY'), 'para hoy', 'para hoy'],
		['PROXIMA', contar('PROXIMA'), 'próximo', 'próximos'],
	].filter(([, n]) => n > 0)
		.map(([estado, n, uno, varios]) => el('span', `rounded-full px-2.5 py-1 ring-1 ${ESTILO_ESTADO[estado]}`,
			`${n} ${n === 1 ? uno : varios}`));
	resumen.replaceChildren(...chips);
}

/** One customer + product to follow up. */
function filaRecompra(r, recargar) {
	const error = el('p', { class: 'mt-2 text-sm text-red-700', role: 'alert', hidden: true });

	return el('li', 'py-4 first:pt-0 last:pb-0',
		el('div', 'flex items-start justify-between gap-3',
			el('div', 'min-w-0',
				el('p', 'font-semibold text-slate-900',
					r.cliente, ' ', el('span', 'text-xs font-normal text-slate-500', `(${r.codigoCliente})`)),
				el('p', 'mt-0.5 text-sm text-slate-700',
					`${r.cantidad} × ${r.producto}`, r.presentacion ? ` · ${r.presentacion}` : ''),
				el('p', 'mt-0.5 text-xs text-slate-500',
					`Compró ${haceDias(r.diasDesdeCompra)} (${fechaCorta(r.fechaCompra)})`)),
			el('span', `shrink-0 rounded-full px-2.5 py-1 text-xs font-medium ring-1 ${ESTILO_ESTADO[r.estado]}`,
				textoEstado(r))),
		el('div', 'mt-3 flex flex-wrap gap-2',
			...enlacesContacto(r),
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

// --- WhatsApp and call --------------------------------------------------------

const CLASE_BOTON = 'inline-flex items-center gap-1.5 rounded-lg px-3 py-2 text-sm font-medium';

function enlacesContacto(r) {
	const numero = numeroInternacional(r.telefono);
	if (!numero) {
		return [el('span', 'self-center text-xs text-slate-500', 'Sin teléfono registrado')];
	}
	const mensaje = `Hola ${r.cliente}, ¿cómo está? Le escribimos para saber si desea pedir de nuevo `
		+ `${r.producto}${r.presentacion ? ` (${r.presentacion})` : ''}.`;
	return [
		el('a', {
			class: `${CLASE_BOTON} bg-green-600 text-white hover:bg-green-700`,
			href: `https://wa.me/${numero}?text=${encodeURIComponent(mensaje)}`,
			target: '_blank',
			rel: 'noopener noreferrer',
		}, 'WhatsApp'),
		el('a', {
			class: `${CLASE_BOTON} bg-slate-100 text-slate-700 hover:bg-slate-200`,
			href: `tel:+${numero}`,
		}, 'Llamar'),
	];
}

/**
 * Digits only, with the Honduras code added to 8-digit local numbers:
 * "+504 9876-5432" and "9876 5432" both become "50498765432". Null when the
 * phone is missing or too short to be real.
 */
export function numeroInternacional(telefono) {
	const digitos = String(telefono ?? '').replace(/\D/g, '');
	if (digitos.length === 8) {
		return PREFIJO_HONDURAS + digitos;
	}
	return digitos.length >= 10 ? digitos : null;
}

// --- "Marcar contactado" ------------------------------------------------------

/**
 * First tap asks for confirmation (a stray tap on a phone must not close a
 * reminder), the second one within a few seconds marks it.
 */
function botonContactado(r, error, recargar) {
	const TEXTO = 'Marcar contactado';
	const boton = el('button', {
		type: 'button',
		class: `${CLASE_BOTON} border border-marca-600 text-marca-700 hover:bg-marca-50 disabled:opacity-60`,
	}, TEXTO);
	let esperando = null;

	const reiniciar = () => {
		clearTimeout(esperando);
		esperando = null;
		boton.textContent = TEXTO;
	};

	boton.addEventListener('click', async () => {
		if (!esperando) {
			boton.textContent = 'Toque otra vez para confirmar';
			esperando = setTimeout(reiniciar, MS_CONFIRMAR);
			return;
		}
		reiniciar();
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
