/**
 * Tiny helper to build DOM elements. Text is always added as text nodes, never
 * parsed as HTML, so data from the server can never inject markup or scripts.
 */

let temporizadorAviso = null;

/**
 * Shows a short message at the bottom of the screen for a few seconds
 * (e.g. "Salida registrada"). Screen readers announce it too.
 *
 * @param {'ok'|'error'} tipo
 */
export function avisar(texto, tipo = 'ok') {
	let caja = document.getElementById('aviso');
	if (!caja) {
		caja = el('div', { id: 'aviso', role: 'status', 'aria-live': 'polite' });
		document.body.append(caja);
	}
	caja.className = 'fixed inset-x-4 bottom-20 z-50 mx-auto max-w-md rounded-xl px-4 py-3 text-sm font-medium '
		+ 'shadow-lg md:bottom-6 ' + (tipo === 'error' ? 'bg-red-700 text-white' : 'bg-slate-900 text-white');
	caja.textContent = texto;
	caja.hidden = false;
	clearTimeout(temporizadorAviso);
	temporizadorAviso = setTimeout(() => { caja.hidden = true; }, 4000);
}

/**
 * el('p', 'text-sm', 'Hola ', el('b', null, nombre))
 *
 * @param {string} etiqueta  tag name
 * @param {string|null|Object} clases  CSS classes, or an object of attributes
 *        ({ class, href, type, 'aria-label', ... })
 * @param {...(Node|string|number|null|false)} hijos  children; null/false are skipped
 */
export function el(etiqueta, clases, ...hijos) {
	const nodo = document.createElement(etiqueta);
	if (typeof clases === 'string') {
		nodo.className = clases;
	} else if (clases) {
		for (const [nombre, valor] of Object.entries(clases)) {
			if (valor !== null && valor !== undefined && valor !== false) {
				nodo.setAttribute(nombre, valor === true ? '' : String(valor));
			}
		}
	}
	for (const hijo of hijos) {
		if (hijo !== null && hijo !== undefined && hijo !== false) {
			nodo.append(hijo instanceof Node ? hijo : String(hijo));
		}
	}
	return nodo;
}

/**
 * Small in-page yes/no window (never the browser's confirm(), which blocks the
 * page). Resolves true on "yes", false on "Cancelar", Esc or a tap outside.
 * {@code peligro} paints the "yes" button red (deactivate, delete...).
 */
export function confirmar(titulo, texto, textoSi, { peligro = false } = {}) {
	return new Promise((resolver) => {
		const si = el('button', {
			type: 'button',
			class: `rounded-lg px-4 py-2.5 text-sm font-semibold text-white ${peligro ? 'bg-red-700 hover:bg-red-800' : 'bg-marca-700 hover:bg-marca-800'}`,
		}, textoSi);
		const no = el('button', {
			type: 'button', class: 'rounded-lg px-4 py-2.5 text-sm font-medium text-slate-600 hover:bg-slate-100',
		}, 'Cancelar');
		const dialogo = el('dialog', {
			class: 'm-auto w-[calc(100%-2rem)] max-w-sm rounded-2xl bg-white p-0 shadow-xl backdrop:bg-slate-900/50',
			'aria-label': titulo,
		}, el('div', 'space-y-4 p-5',
			el('h2', 'text-lg font-semibold text-slate-900', titulo),
			el('p', 'text-sm text-slate-600', texto),
			el('div', 'flex justify-end gap-2', no, si)));
		let respuesta = false;
		si.addEventListener('click', () => { respuesta = true; dialogo.close(); });
		no.addEventListener('click', () => dialogo.close());
		dialogo.addEventListener('click', (evento) => { if (evento.target === dialogo) dialogo.close(); });
		dialogo.addEventListener('close', () => { dialogo.remove(); resolver(respuesta); });
		document.body.append(dialogo);
		dialogo.showModal();
		no.focus();
	});
}

/** Folds an optional field away under "+ Agregar nota (opcional)". */
export function notaPlegable(campo) {
	return el('details', null,
		el('summary', 'cursor-pointer list-none [&::-webkit-details-marker]:hidden py-1 text-sm font-medium text-marca-700', '+ Agregar nota (opcional)'),
		el('div', 'mt-1', campo));
}

/**
 * Title of the top bar and its "←" button. {@code volver} null hides the arrow;
 * {@code hasta} is the screen size from which the arrow is not needed.
 */
export function ponerCabecera(titulo, volver = null, hasta = 'md') {
	document.getElementById('titulo-seccion').textContent = titulo;
	const boton = document.getElementById('boton-volver');
	boton.hidden = !volver;
	boton.onclick = volver;
	boton.classList.toggle('md:hidden', hasta === 'md');
	boton.classList.toggle('lg:hidden', hasta === 'lg');
}

// --- unsaved work -------------------------------------------------------------

let pendiente = null;

/** A screen with unsaved work says how to check it; null when there is none. */
export function protegerSalida(hayPendiente) {
	pendiente = hayPendiente;
}

export function hayTrabajoPendiente() {
	return Boolean(pendiente?.());
}

/** Asks before throwing unsaved work away. True when it is fine to leave. */
export async function puedeSalir() {
	if (!hayTrabajoPendiente()) {
		return true;
	}
	const si = await confirmar('¿Salir sin confirmar la venta?',
		'Se perderán los productos de la canasta.', 'Salir y vaciar', { peligro: true });
	if (si) {
		pendiente = null;
	}
	return si;
}

// Reload or close the tab: the browser shows its own warning.
globalThis.addEventListener?.('beforeunload', (evento) => {
	if (hayTrabajoPendiente()) {
		evento.preventDefault();
		evento.returnValue = '';
	}
});
