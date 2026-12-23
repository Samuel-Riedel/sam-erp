/**
 * Sales summary: how many sales in a period and who bought. One sale is
 * everything sold in one go, however many products it has.
 * Read-only (GET /api/inventario/ventas/resumen).
 */

import { api } from './api.js';
import { el } from './dom.js';
import { hoyHonduras, sumarDias } from './honduras.js';

const CLASE_FECHA = 'mt-1 w-full rounded-lg border border-borde bg-superficie px-3 py-2.5 text-base focus:border-acento focus:outline-none focus:ring-2 focus:ring-acento/30';
const CLASE_ATAJO = 'rounded-lg bg-superficie px-3 py-2 text-sm font-medium text-tinta ring-1 ring-borde hover:bg-superficie-alt';

export function pintarResumen(contenedor) {
	const desde = el('input', { type: 'date', class: CLASE_FECHA });
	const hasta = el('input', { type: 'date', class: CLASE_FECHA });
	const resultado = el('div', { class: 'mt-4', 'aria-live': 'polite' });
	let peticion = 0;

	async function cargar() {
		if (!desde.value || !hasta.value) {
			return;
		}
		const numero = ++peticion;
		let nodos;
		try {
			const consulta = new URLSearchParams({ desde: desde.value, hasta: hasta.value });
			nodos = pintarDatos(await api(`/api/inventario/ventas/resumen?${consulta}`));
		} catch (error) {
			nodos = [el('p', { class: 'rounded-xl bg-red-50 px-4 py-3 text-sm text-red-700', role: 'alert' }, error.message)];
		}
		if (numero === peticion) {
			resultado.replaceChildren(...nodos);
		}
	}

	const elegir = (inicio, fin) => {
		desde.value = inicio;
		hasta.value = fin;
		cargar();
	};
	const esteMes = () => elegir(`${hoyHonduras().slice(0, 8)}01`, hoyHonduras());
	const mesAnterior = () => {
		const ultimoDia = sumarDias(`${hoyHonduras().slice(0, 8)}01`, -1);
		elegir(`${ultimoDia.slice(0, 8)}01`, ultimoDia);
	};
	const atajo = (texto, accion) => {
		const boton = el('button', { type: 'button', class: CLASE_ATAJO }, texto);
		boton.addEventListener('click', accion);
		return boton;
	};

	desde.addEventListener('change', cargar);
	hasta.addEventListener('change', cargar);

	contenedor.append(
		el('div', 'flex flex-wrap gap-2', atajo('Este mes', esteMes), atajo('Mes anterior', mesAnterior)),
		el('div', 'mt-3 grid grid-cols-2 gap-3 sm:max-w-md',
			el('label', 'text-sm font-medium text-tinta', 'Desde', desde),
			el('label', 'text-sm font-medium text-tinta', 'Hasta', hasta)),
		resultado);

	esteMes();
}

function pintarDatos(datos) {
	const cifra = (valor, texto) => el('div', 'rounded-2xl bg-superficie p-4 text-center shadow-sm ring-1 ring-borde',
		el('p', 'text-3xl font-bold text-tinta', String(valor)),
		el('p', 'text-sm text-tenue', texto));

	const cifras = el('div', 'grid grid-cols-2 gap-3 sm:max-w-md',
		cifra(datos.totalVentas, datos.totalVentas === 1 ? 'venta' : 'ventas'),
		cifra(datos.clientes.length, datos.clientes.length === 1 ? 'cliente' : 'clientes'));

	if (datos.totalVentas === 0) {
		return [cifras, el('p', 'mt-3 text-sm text-tenue', 'No hay ventas en estas fechas.')];
	}

	const fila = (nombre, codigo, ventas) => el('li', 'flex items-baseline justify-between gap-3 px-4 py-3 text-sm',
		el('span', 'min-w-0',
			el('span', 'font-medium text-tinta', nombre),
			codigo && el('span', 'whitespace-nowrap text-xs text-tenue', ` · ${codigo}`)),
		el('span', 'shrink-0 font-semibold text-tinta', `${ventas} ${ventas === 1 ? 'venta' : 'ventas'}`));

	return [cifras, el('ul', 'mt-3 divide-y divide-borde rounded-2xl bg-superficie shadow-sm ring-1 ring-borde',
		...datos.clientes.map((c) => fila(c.cliente, c.codigoCliente, c.ventas)),
		datos.ventasSinCliente > 0 && fila('Sin cliente anotado', null, datos.ventasSinCliente))];
}
