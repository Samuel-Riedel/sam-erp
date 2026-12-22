/**
 * Short "new customer" card shown inside the sale window: name, optional phone
 * and type. Nothing is saved by the card itself: the server creates the
 * customer together with the sale (both or neither). If an existing customer
 * looks alike, the user must pick it or say it is another person.
 */


import { api } from './api.js';
import { el } from './dom.js';
import { PAISES, PREFIJO_HONDURAS, unirTelefono } from './telefono.js';

const CAMPO = 'mt-1 block w-full rounded-lg border border-slate-300 px-3 py-2.5 text-base focus:border-marca-600 focus:outline-none focus:ring-2 focus:ring-marca-600/30';
const TRATAMIENTOS = new Set(['don', 'dona', 'sr', 'sra', 'senor', 'senora', 'la', 'el', 'de']);

/** Without capitals, accents or extra spaces: "Doña  Sofía" -> "dona sofia". */
function limpio(texto) {
	return texto.normalize('NFD').replace(/\p{M}/gu, '').replace(/\s+/g, ' ').trim().toLowerCase();
}

/** Customers sharing a meaningful word of the name, or the phone. */
async function parecidos(nombre, telefono) {
	const palabras = limpio(nombre).split(' ').filter((p) => p.length >= 3 && !TRATAMIENTOS.has(p));
	const digitos = telefono.replace(/\D/g, '');
	const consultas = [...palabras, ...(digitos.length >= 8 ? [digitos] : [])];
	const listas = await Promise.all(consultas.map((q) => api(`/api/clientes?q=${encodeURIComponent(q)}`)));
	return [...new Map(listas.flat().map((c) => [c.id, c])).values()].slice(0, 5);
}

/**
 * @param {string} inicial what was typed in the customer search (a name or a phone)
 * @param {(cliente: object) => void} alElegir an existing customer picked from the list
 * @param {(nombre: string) => void} alNombrar the name typed so far
 * @param {() => void} alQuitar
 * @returns {{nodo: HTMLElement, revisar: () => Promise<object|null>}} revisar gives the
 *          customer to send with the sale, or null when something must be fixed first
 */
export function fichaClienteNuevo(inicial, alElegir, alNombrar, alQuitar) {
	const nombre = el('input', { id: 'nuevo-nombre', type: 'text', maxlength: 150, autocomplete: 'off', class: CAMPO });
	const esTelefono = /^[0-9 ()+-]+$/.test(inicial);
	nombre.value = esTelefono ? '' : inicial;
	const pais = el('select', { 'aria-label': 'País del teléfono', class: CAMPO.replace('block w-full', 'w-auto max-w-[9rem]') },
		...PAISES.map((p) => el('option', { value: p.prefijo }, `${p.nombre} +${p.prefijo}`)));
	pais.value = PREFIJO_HONDURAS;
	const telefono = el('input', { id: 'nuevo-telefono', type: 'tel', maxlength: 25, autocomplete: 'off', class: CAMPO.replace('w-full', 'min-w-0 flex-1'), placeholder: '9876-5432' });
	telefono.value = esTelefono ? inicial : '';
	const tipo = el('select', { id: 'nuevo-tipo', class: CAMPO },
		el('option', { value: 'DETALLE' }, 'Detalle'), el('option', { value: 'MAYORISTA' }, 'Mayorista'));
	const lista = el('div', { 'aria-live': 'polite' });
	const error = el('p', { class: 'text-sm text-red-700', role: 'alert' });
	error.hidden = true;
	const quitar = el('button', { type: 'button', class: 'text-sm font-medium text-slate-600 hover:underline' }, 'Quitar cliente nuevo');
	let otraPersona = false;

	const etiqueta = (para, texto, ...extra) => el('label', { for: para, class: 'block text-sm font-medium text-slate-700' }, texto, ...extra);

	const fallo = (texto, campo) => {
		error.textContent = texto;
		error.hidden = false;
		campo?.focus();
	};

	const mostrarParecidos = (clientes) => {
		if (clientes.length === 0 || otraPersona) {
			lista.replaceChildren();
			return;
		}
		const distinta = el('button', { type: 'button', class: 'mt-2 rounded-lg px-3 py-2 text-sm font-medium text-marca-700 ring-1 ring-marca-600 hover:bg-marca-50' }, 'Es otra persona');
		distinta.addEventListener('click', () => {
			otraPersona = true;
			error.hidden = true;
			lista.replaceChildren();
		});
		lista.replaceChildren(
			el('p', 'text-xs font-medium text-amber-800', '¿Es alguno de estos? Tóquelo, o diga que es otra persona:'),
			el('ul', 'mt-1 rounded-lg bg-white ring-1 ring-slate-200', ...clientes.map((c) => {
				const opcion = el('button', { type: 'button', class: 'block w-full px-3 py-2 text-left text-sm hover:bg-slate-50' },
					el('span', 'font-medium text-slate-900', c.nombre), ' ',
					el('span', 'text-xs text-slate-500', `${c.codigoCliente}${c.telefono ? ` · ${c.telefono}` : ''}`));
				opcion.addEventListener('click', () => alElegir(c));
				return el('li', null, opcion);
			})),
			distinta);
	};

	let espera = null;
	let peticion = 0;
	const buscarParecidos = async () => {
		const numero = ++peticion;
		try {
			const clientes = await parecidos(nombre.value, telefono.value);
			if (numero === peticion) {
				mostrarParecidos(clientes);
			}
		} catch {
			// only a help while typing; revisar() checks again before the sale
		}
	};
	const alEscribir = () => {
		otraPersona = false;
		error.hidden = true;
		clearTimeout(espera);
		espera = setTimeout(buscarParecidos, 300);
	};
	nombre.addEventListener('input', () => { alNombrar(nombre.value.trim()); alEscribir(); });
	telefono.addEventListener('input', alEscribir);
	quitar.addEventListener('click', alQuitar);

	const revisar = async () => {
		error.hidden = true;
		if (!nombre.value.trim()) {
			fallo('Escriba el nombre del cliente nuevo.', nombre);
			return null;
		}
		const tel = unirTelefono(pais.value, telefono.value);
		if (tel.error) {
			fallo(tel.error, telefono);
			return null;
		}
		if (!otraPersona) {
			let clientes;
			try {
				clientes = await parecidos(nombre.value, telefono.value);
			} catch (e) {
				fallo(e.message);
				return null;
			}
			if (clientes.length > 0) {
				mostrarParecidos(clientes);
				fallo('Antes de vender, elija el cliente de la lista o toque «Es otra persona».');
				error.scrollIntoView({ block: 'nearest' });
				return null;
			}
		}
		return { nombre: nombre.value.trim(), telefono: tel.telefono, tipoCliente: tipo.value };
	};

	const nodo = el('div', 'mt-1 space-y-3 rounded-lg bg-slate-50 p-3 ring-1 ring-slate-200',
		el('p', 'text-sm font-semibold text-slate-900', 'Cliente nuevo'),
		el('div', null, etiqueta('nuevo-nombre', 'Nombre'), nombre),
		el('div', null,
			etiqueta('nuevo-telefono', 'Teléfono', el('span', 'font-normal text-slate-400', ' (opcional)')),
			el('div', 'flex gap-2', pais, telefono)),
		el('div', null, etiqueta('nuevo-tipo', 'Tipo de cliente'), tipo),
		lista, error,
		el('p', 'text-xs text-slate-500', 'Se guardará junto con la venta.'),
		quitar);
	// Enter here must not submit the sale.
	nodo.addEventListener('keydown', (evento) => {
		if (evento.key === 'Enter' && evento.target.tagName !== 'BUTTON') {
			evento.preventDefault();
		}
	});

	buscarParecidos();
	return { nodo, revisar };
}
