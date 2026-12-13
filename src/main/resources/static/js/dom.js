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
