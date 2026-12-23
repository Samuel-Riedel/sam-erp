/**
 * "Nueva venta" (#/vender). For now it opens the multi-product sale window;
 * the full catalogue screen arrives with the next UX delivery
 * (docs/UX-DISENO-SAM.md, section 4).
 */

import { el } from './dom.js';
import { abrirPedido } from './pedido.js';

export function pintarVender(contenedor) {
	const boton = el('button', {
		type: 'button', class: 'mt-4 rounded-lg bg-marca-700 px-6 py-3 text-sm font-semibold text-white hover:bg-marca-800',
	}, '+ Nueva venta');
	boton.addEventListener('click', () => abrirPedido('SALIDA', () => {}));
	contenedor.append(el('div', 'mx-auto max-w-md rounded-2xl bg-white p-6 text-center shadow-sm ring-1 ring-slate-200',
		el('p', 'text-sm text-slate-600', 'Elija los productos, el cliente si quiere, y confirme.'),
		boton));
	abrirPedido('SALIDA', () => {});
}
