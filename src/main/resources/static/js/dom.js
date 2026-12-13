/**
 * Tiny helper to build DOM elements. Text is always added as text nodes, never
 * parsed as HTML, so data from the server can never inject markup or scripts.
 */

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
