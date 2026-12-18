/**
 * Clientes: customer directory. Quick lookup by name, phone or CLI code,
 * quick registration and editing (contact, type, repurchase cycle, notes,
 * active flag). Every logged-in role can do all of it (business rule 6).
 * A SUPER_USER can also delete a customer entered by mistake, but only while it
 * has no movements: the server refuses it otherwise (the kardex keeps its customers).
 *
 * The form checks the same rules as the server (CrearClienteRequest /
 * ActualizarClienteRequest) so mistakes are explained in Spanish before
 * anything is sent; the server checks them again anyway.
 */

import { api } from './api.js';
import { abrirHistorialCliente } from './historial-cliente.js';
import { avisar, confirmar, el } from './dom.js';
import { fechaCorta } from './honduras.js';
import {
	OTRO_PAIS, PAISES, PESTANA_WHATSAPP, enlaceWhatsApp, numeroInternacional, separarTelefono, unirTelefono,
} from './telefono.js';

const ESPERA_BUSQUEDA_MS = 250;
const CICLO_POR_DEFECTO = 30;
const PATRON_TELEFONO = /^[0-9 +()-]*$/;

const TIPOS = {
	DETALLE: 'Detalle',
	MAYORISTA: 'Mayorista',
};

const CLASE_CAMPO = 'mt-1 block w-full rounded-lg border border-slate-300 bg-white px-3 py-2.5 text-base focus:border-marca-600 focus:outline-none focus:ring-2 focus:ring-marca-600/30';

/**
 * @param {HTMLElement} contenedor
 * @param {{rol: string}} actual the logged-in account
 */
export function pintarClientes(contenedor, actual) {
	const puedeBorrar = actual?.rol === 'SUPER_USER';
	const buscador = el('input', {
		type: 'search',
		placeholder: 'Nombre, teléfono o CLI-0001',
		'aria-label': 'Buscar cliente',
		class: `${CLASE_CAMPO} mt-0 sm:max-w-sm`,
	});
	const inactivos = el('input', { type: 'checkbox', class: 'h-4 w-4 accent-marca-700' });
	const nuevo = el('button', {
		type: 'button',
		class: 'rounded-lg bg-marca-700 px-4 py-2.5 text-sm font-semibold text-white hover:bg-marca-800',
	}, '+ Nuevo cliente');
	const lista = el('div', 'mt-4', el('p', 'text-sm text-slate-500', 'Cargando…'));

	contenedor.append(
		el('div', 'flex flex-col gap-3 sm:flex-row sm:items-center',
			buscador,
			el('label', 'inline-flex items-center gap-2 text-sm text-slate-700', inactivos, 'Incluir inactivos'),
			el('div', 'sm:ml-auto', nuevo)),
		lista);

	let peticion = 0;
	const cargar = async () => {
		const numero = ++peticion;
		const consulta = new URLSearchParams();
		if (buscador.value.trim()) {
			consulta.set('q', buscador.value.trim());
		}
		if (inactivos.checked) {
			consulta.set('incluirInactivos', 'true');
		}
		try {
			const clientes = await api(`/api/clientes?${consulta}`);
			if (numero === peticion) {
				pintarLista(lista, clientes, cargar, Boolean(buscador.value.trim()), puedeBorrar);
			}
		} catch (error) {
			if (numero === peticion) {
				lista.replaceChildren(el('p', { class: 'rounded-xl bg-red-50 px-4 py-3 text-sm text-red-700', role: 'alert' },
					error.message));
			}
		}
	};

	let espera = null;
	buscador.addEventListener('input', () => {
		clearTimeout(espera);
		espera = setTimeout(cargar, ESPERA_BUSQUEDA_MS);
	});
	inactivos.addEventListener('change', cargar);
	nuevo.addEventListener('click', () => abrirFormulario(null, cargar, false));

	cargar();
}

function pintarLista(lista, clientes, recargar, buscando, puedeBorrar) {
	if (clientes.length === 0) {
		lista.replaceChildren(el('p', 'rounded-xl bg-white px-4 py-6 text-center text-sm text-slate-500 ring-1 ring-slate-200',
			buscando ? 'Ningún cliente coincide con la búsqueda.' : 'Todavía no hay clientes registrados.'));
		return;
	}
	lista.replaceChildren(
		el('p', 'mb-3 text-sm text-slate-500', clientes.length === 1 ? '1 cliente' : `${clientes.length} clientes`),
		el('ul', 'grid gap-3 lg:grid-cols-2', ...clientes.map((c) => tarjetaCliente(c, recargar, puedeBorrar))));
}

function tarjetaCliente(c, recargar, puedeBorrar) {
	const editar = el('button', {
		type: 'button',
		class: 'rounded-lg px-3 py-1.5 text-sm font-medium text-marca-700 ring-1 ring-marca-600 hover:bg-marca-50',
	}, 'Editar');
	editar.addEventListener('click', () => abrirFormulario(c, recargar, puedeBorrar));
	const compras = el('button', {
		type: 'button',
		class: 'rounded-lg bg-marca-700 px-3 py-1.5 text-sm font-medium text-white hover:bg-marca-800',
	}, 'Compras');
	compras.addEventListener('click', () => abrirHistorialCliente(c));

	return el('li', `rounded-2xl bg-white p-4 shadow-sm ring-1 ring-slate-200 ${c.activo ? '' : 'opacity-70'}`,
		el('div', 'flex items-start justify-between gap-3',
			el('div', 'min-w-0',
				el('p', 'font-semibold text-slate-900', c.nombre),
				el('p', 'mt-0.5 flex flex-wrap items-center gap-1.5 text-xs text-slate-500',
					el('span', 'font-medium text-slate-700', c.codigoCliente),
					el('span', 'rounded-full bg-slate-100 px-2 py-0.5 text-slate-700', TIPOS[c.tipoCliente] ?? c.tipoCliente),
					!c.activo && el('span', 'rounded-full bg-red-50 px-2 py-0.5 text-red-700 ring-1 ring-red-200', 'Inactivo'))),
			el('div', 'flex shrink-0 gap-2', compras, editar)),
		el('dl', 'mt-3 grid grid-cols-[auto_1fr] gap-x-3 gap-y-1 text-sm',
			el('dt', 'text-slate-500', 'Recompra'),
			el('dd', 'text-slate-900', `cada ${c.frecuenciaRecompraDias} ${c.frecuenciaRecompraDias === 1 ? 'día' : 'días'}`),
			el('dt', 'text-slate-500', 'Teléfono'),
			el('dd', null, c.telefono ? contactoTelefono(c) : el('span', 'text-slate-400', '—')),
			c.direccion && el('dt', 'text-slate-500', 'Dirección'),
			c.direccion && el('dd', 'text-slate-700', c.direccion),
			c.notas && el('dt', 'text-slate-500', 'Notas'),
			c.notas && el('dd', 'whitespace-pre-line text-slate-700', c.notas)),
		el('p', 'mt-2 text-xs text-slate-400', `Registrado el ${fechaCorta(c.creadoEn.slice(0, 10))}`));
}

/** Phone (tap to call) and a WhatsApp link: WhatsApp Web on a computer, the app on a phone. */
function contactoTelefono(c) {
	const numero = numeroInternacional(c.telefono);
	if (!numero) {
		return el('span', 'text-slate-700', c.telefono);
	}
	return el('span', 'flex flex-wrap items-center gap-x-3 gap-y-1',
		el('a', { href: `tel:+${numero}`, class: 'text-marca-700 hover:underline' }, c.telefono),
		el('a', {
			href: enlaceWhatsApp(numero, `Hola ${c.nombre}, ¿cómo está?`),
			target: PESTANA_WHATSAPP,
			rel: 'noopener noreferrer',
			class: 'rounded-md bg-green-600 px-2 py-0.5 text-xs font-medium text-white hover:bg-green-700',
		}, 'WhatsApp'));
}

// --- create / edit window -----------------------------------------------------

/**
 * @param {object|null} cliente null to register a new one
 * @param {() => void} alTerminar called after a successful save
 */
function abrirFormulario(cliente, alTerminar, puedeBorrar) {
	const editando = Boolean(cliente);
	const campo = (id, etiqueta, control, ayuda) => el('div', null,
		el('label', { for: id, class: 'block text-sm font-medium text-slate-700' }, ...etiqueta),
		control,
		ayuda && el('p', 'mt-1 text-xs text-slate-500', ayuda));
	const opcional = () => el('span', 'font-normal text-slate-400', ' (opcional)');

	const nombre = el('input', { id: 'cli-nombre', type: 'text', maxlength: 150, required: true, autocomplete: 'off', class: CLASE_CAMPO });
	// Phone = country (Honduras by default) + local number; stored as "+504 9876-5432".
	const CLASE_SIN_ANCHO = CLASE_CAMPO.replace(' w-full', '');
	const pais = el('select', { id: 'cli-pais', 'aria-label': 'País del teléfono', class: `${CLASE_SIN_ANCHO} w-auto max-w-[11rem]` },
		...PAISES.map((p) => el('option', { value: p.prefijo }, `${p.nombre} +${p.prefijo}`)),
		el('option', { value: OTRO_PAIS }, 'Otro país…'));
	const prefijoOtro = el('input', {
		id: 'cli-prefijo', type: 'text', inputmode: 'numeric', maxlength: 5, autocomplete: 'off',
		'aria-label': 'Código del país', placeholder: '+971', class: `${CLASE_SIN_ANCHO} w-20`, hidden: true,
	});
	const telefono = el('input', { id: 'cli-telefono', type: 'tel', maxlength: 25, autocomplete: 'off', class: `${CLASE_SIN_ANCHO} min-w-0 flex-1`, placeholder: '9876-5432' });
	const ayudaTelefono = el('p', 'mt-1 text-xs text-slate-500');
	const actualizarPais = () => {
		const otro = pais.value === OTRO_PAIS;
		prefijoOtro.hidden = !otro;
		telefono.placeholder = pais.value === '504' ? '9876-5432' : 'Número sin el código del país';
		ayudaTelefono.textContent = otro
			? 'Escriba el código del país (por ejemplo +971) y luego el número.'
			: 'Si el cliente tiene número de otro país, cámbielo en la lista.';
	};
	pais.addEventListener('change', () => { actualizarPais(); (pais.value === OTRO_PAIS ? prefijoOtro : telefono).focus(); });
	const tipo = el('select', { id: 'cli-tipo', required: true, class: CLASE_CAMPO },
		...Object.entries(TIPOS).map(([valor, texto]) => el('option', { value: valor }, texto)));
	const frecuencia = el('input', { id: 'cli-frecuencia', type: 'number', inputmode: 'numeric', min: 1, max: 365, step: 1, required: true, class: CLASE_CAMPO });
	const direccion = el('input', { id: 'cli-direccion', type: 'text', maxlength: 255, autocomplete: 'off', class: CLASE_CAMPO });
	const notas = el('textarea', { id: 'cli-notas', rows: 3, maxlength: 2000, class: CLASE_CAMPO });
	const activo = el('input', { id: 'cli-activo', type: 'checkbox', class: 'h-4 w-4 accent-marca-700' });

	nombre.value = cliente?.nombre ?? '';
	const guardadoTel = separarTelefono(cliente?.telefono);
	if (PAISES.some((p) => p.prefijo === guardadoTel.prefijo)) {
		pais.value = guardadoTel.prefijo;
	} else {
		pais.value = OTRO_PAIS;
		prefijoOtro.value = `+${guardadoTel.prefijo}`;
	}
	telefono.value = guardadoTel.local;
	actualizarPais();
	tipo.value = cliente?.tipoCliente ?? 'DETALLE';
	frecuencia.value = cliente?.frecuenciaRecompraDias ?? CICLO_POR_DEFECTO;
	direccion.value = cliente?.direccion ?? '';
	notas.value = cliente?.notas ?? '';
	activo.checked = cliente?.activo ?? true;

	const error = el('p', { class: 'rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700', role: 'alert', hidden: true });
	const guardar = el('button', {
		type: 'submit',
		class: 'rounded-lg bg-marca-700 px-4 py-2.5 text-sm font-semibold text-white hover:bg-marca-800 disabled:opacity-50',
	}, editando ? 'Guardar cambios' : 'Registrar cliente');
	const cancelar = el('button', {
		type: 'button', class: 'rounded-lg px-4 py-2.5 text-sm font-medium text-slate-600 hover:bg-slate-100',
	}, 'Cancelar');
	const borrar = editando && puedeBorrar && el('button', {
		type: 'button', class: 'mr-auto rounded-lg px-3 py-2.5 text-sm font-medium text-red-700 hover:bg-red-50',
	}, 'Borrar cliente');

	const formulario = el('form', { class: 'space-y-4 p-5', novalidate: true },
		el('div', null,
			el('h2', 'text-lg font-semibold text-slate-900', editando ? 'Editar cliente' : 'Nuevo cliente'),
			editando
				? el('p', 'text-sm text-slate-500', `${cliente.codigoCliente} · el código no cambia`)
				: el('p', 'text-sm text-slate-500', 'El código CLI se asigna al guardar.')),
		campo('cli-nombre', ['Nombre'], nombre),
		el('div', null,
			el('label', { for: 'cli-telefono', class: 'block text-sm font-medium text-slate-700' }, 'Teléfono', opcional()),
			el('div', 'flex gap-2', pais, prefijoOtro, telefono),
			ayudaTelefono),
		campo('cli-tipo', ['Tipo de cliente'], tipo),
		campo('cli-frecuencia', ['Recompra cada (días)'], frecuencia,
			editando ? 'Un cambio solo afecta a las ventas nuevas: los recordatorios ya creados mantienen su fecha.'
				: 'Cada cuántos días suele volver a comprar. Normalmente 30.'),
		campo('cli-direccion', ['Dirección', opcional()], direccion),
		campo('cli-notas', ['Notas', opcional()], notas),
		editando && el('label', 'flex items-start gap-2 text-sm text-slate-700', activo,
			el('span', null, 'Cliente activo',
				el('span', 'block text-xs text-slate-500',
					'Si lo desactiva, deja de salir en la lista y en "Clientes por contactar". Su historial se conserva.'))),
		error,
		el('div', 'flex justify-end gap-2', borrar, cancelar, guardar));

	const dialogo = el('dialog', {
		class: 'm-auto max-h-[calc(100dvh-2rem)] w-[calc(100%-2rem)] max-w-lg overflow-y-auto rounded-2xl bg-white p-0 shadow-xl backdrop:bg-slate-900/50',
		'aria-label': editando ? `Editar ${cliente.nombre}` : 'Nuevo cliente',
	}, formulario);

	cancelar.addEventListener('click', () => dialogo.close());
	dialogo.addEventListener('close', () => dialogo.remove());

	if (borrar) {
		borrar.addEventListener('click', async () => {
			const seguro = await confirmar(`¿Borrar a ${cliente.nombre}?`,
				`Se borra ${cliente.codigoCliente} para siempre. Solo es posible si nunca se le registró una venta; `
					+ 'si ya tiene ventas, desactívelo en lugar de borrarlo.',
				'Sí, borrar', { peligro: true });
			if (!seguro) {
				return;
			}
			borrar.disabled = true;
			error.hidden = true;
			try {
				await api(`/api/clientes/${encodeURIComponent(cliente.id)}`, { method: 'DELETE' });
				dialogo.close();
				avisar(`Cliente borrado: ${cliente.nombre} (${cliente.codigoCliente}).`);
				alTerminar();
			} catch (e) {
				error.textContent = e.message;
				error.hidden = false;
				borrar.disabled = false;
			}
		});
	}

	formulario.addEventListener('submit', async (evento) => {
		evento.preventDefault();
		const tel = unirTelefono(pais.value === OTRO_PAIS ? prefijoOtro.value : pais.value, telefono.value);
		if (tel.error) {
			error.textContent = tel.error;
			error.hidden = false;
			(pais.value === OTRO_PAIS && !/^\+?\d{1,4}$/.test(prefijoOtro.value.trim()) ? prefijoOtro : telefono).focus();
			return;
		}
		const datos = {
			nombre: nombre.value.trim(),
			telefono: tel.telefono,
			tipoCliente: tipo.value,
			frecuenciaRecompraDias: Number(frecuencia.value),
			direccion: direccion.value.trim() || null,
			notas: notas.value.trim() || null,
		};
		if (editando) {
			datos.activo = activo.checked;
		}

		const problema = validar(datos);
		if (problema) {
			error.textContent = problema.mensaje;
			error.hidden = false;
			({ nombre, telefono, frecuencia })[problema.campo]?.focus();
			return;
		}

		guardar.disabled = true;
		error.hidden = true;
		try {
			const guardado = await api(editando ? `/api/clientes/${encodeURIComponent(cliente.id)}` : '/api/clientes', {
				method: editando ? 'PUT' : 'POST',
				body: datos,
			});
			dialogo.close();
			avisar(editando
				? `Cliente actualizado: ${guardado.nombre} (${guardado.codigoCliente}).`
				: `Cliente registrado: ${guardado.nombre} (${guardado.codigoCliente}).`);
			alTerminar();
		} catch (e) {
			error.textContent = e.message;
			error.hidden = false;
			guardar.disabled = false;
		}
	});

	document.body.append(dialogo);
	dialogo.showModal();
	nombre.focus();
}

/** Same limits as the server DTOs. Returns {campo, mensaje} for the first problem, or null. */
export function validar(datos) {
	if (!datos.nombre) {
		return { campo: 'nombre', mensaje: 'Escriba el nombre del cliente.' };
	}
	if (datos.nombre.length > 150) {
		return { campo: 'nombre', mensaje: 'El nombre es demasiado largo (máximo 150 letras).' };
	}
	if (datos.telefono && (!PATRON_TELEFONO.test(datos.telefono) || datos.telefono.length > 30)) {
		return { campo: 'telefono', mensaje: 'El teléfono solo puede tener números, espacios, +, - y paréntesis.' };
	}
	if (!Number.isInteger(datos.frecuenciaRecompraDias) || datos.frecuenciaRecompraDias < 1
		|| datos.frecuenciaRecompraDias > 365) {
		return { campo: 'frecuencia', mensaje: 'La recompra debe ser un número de días entre 1 y 365.' };
	}
	return null;
}
