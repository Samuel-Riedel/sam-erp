/**
 * Sales summary: how many sales in a period and who bought. One sale is
 * everything sold in one go, however many products it has.
 * Read-only (GET /api/inventario/ventas/resumen).
 */

import { api } from './api.js';
import { el } from './dom.js';
import { hoyHonduras, sumarDias } from './honduras.js';

const CLASE_FECHA = 'mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2.5 text-base focus:border-marca-600 focus:outline-none focus:ring-2 focus:ring-marca-600/30';
const CLASE_ATAJO = 'rounded-lg bg-white px-3 py-2 text-sm font-medium text-slate-700 ring-1 ring-slate-200 hover:bg-slate-50';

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
			el('label', 'text-sm font-medium text-slate-700', 'Desde', desde),
			el('label', 'text-sm font-medium text-slate-700', 'Hasta', hasta)),
		resultado);

	esteMes();
}

function pintarDatos(datos) {
	const cifra = (valor, texto) => el('div', 'rounded-2xl bg-white p-4 text-center shadow-sm ring-1 ring-slate-200',
		el('p', 'text-3xl font-bold text-slate-900', String(valor)),
		el('p', 'text-sm text-slate-500', texto));

	const cifras = el('div', 'grid grid-cols-2 gap-3 sm:max-w-md',
		cifra(datos.totalVentas, datos.totalVentas === 1 ? 'venta' : 'ventas'),
		cifra(datos.clientes.length, datos.clientes.length === 1 ? 'cliente' : 'clientes'));

	if (datos.totalVentas === 0) {
		return [cifras, el('p', 'mt-3 text-sm text-slate-500', 'No hay ventas en estas fechas.')];
	}

	const fila = (nombre, codigo, ventas) => el('li', 'flex items-baseline justify-between gap-3 px-4 py-3 text-sm',
		el('span', 'min-w-0',
			el('span', 'font-medium text-slate-900', nombre),
			codigo && el('span', 'whitespace-nowrap text-xs text-slate-500', ` · ${codigo}`)),
		el('span', 'shrink-0 font-semibold text-slate-900', `${ventas} ${ventas === 1 ? 'venta' : 'ventas'}`));

	return [cifras, el('ul', 'mt-3 divide-y divide-slate-100 rounded-2xl bg-white shadow-sm ring-1 ring-slate-200',
		...datos.clientes.map((c) => fila(c.cliente, c.codigoCliente, c.ventas)),
		datos.ventasSinCliente > 0 && fila('Sin cliente anotado', null, datos.ventasSinCliente))];
}
