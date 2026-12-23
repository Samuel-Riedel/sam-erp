/**
 * Inventario: product list with search and low-stock alerts, plus the quick
 * "+ Entrada" / "− Salida" window with a preview of the resulting stock.
 * ADMIN and SUPER_USER also create products ("+ Nuevo producto") and edit them
 * (name, presentation, minimum stock, active). A new product starts with stock 0:
 * stock only changes through movements, so every unit is in the kardex (rule 3).
 * «Vender varios» / «Entrada de varios» open the multi-product window (pedido.js).
 *
 * The preview is only a help: the server checks the stock again inside a
 * locked transaction (business rule 2), so two phones selling at once can
 * never take the stock below zero.
 */

import { api } from './api.js';
import { avisar, el } from './dom.js';
import { fechaCorta, hoyHonduras, sumarDias } from './honduras.js';
import { abrirPedido } from './pedido.js';
import { fichaClienteNuevo } from './cliente-nuevo.js';
import { abrirCategorias, filtroCategorias } from './categorias.js';
import { miniatura, reducirFoto } from './fotos.js';

const ESPERA_BUSQUEDA_MS = 250;

/** Same as the server: only ADMIN (and SUPER_USER, above it) create and edit products. */
export function puedeGestionarProductos(rol) {
	return rol === 'ADMIN' || rol === 'SUPER_USER';
}

/**
 * @param {HTMLElement} contenedor
 * @param {{rol: string}} actual the logged-in account
 */
export function pintarInventario(contenedor, actual) {
	const gestiona = puedeGestionarProductos(actual?.rol);
	const buscador = el('input', {
		type: 'search',
		placeholder: 'Buscar por nombre o PROD-0001',
		'aria-label': 'Buscar producto',
		class: 'w-full rounded-lg border border-slate-300 px-3 py-2.5 text-base focus:border-marca-600 focus:outline-none focus:ring-2 focus:ring-marca-600/30 sm:max-w-sm',
	});
	const soloBajo = el('input', { type: 'checkbox', class: 'h-4 w-4 accent-marca-700' });
	const inactivos = el('input', { type: 'checkbox', class: 'h-4 w-4 accent-marca-700' });
	const nuevo = el('button', {
		type: 'button',
		class: 'rounded-lg bg-marca-700 px-4 py-2.5 text-sm font-semibold text-white hover:bg-marca-800',
	}, '+ Nuevo producto');
	const venderVarios = el('button', {
		type: 'button',
		class: 'flex-1 rounded-lg bg-slate-800 px-4 py-3 text-sm font-semibold text-white hover:bg-slate-900 sm:flex-none',
	}, '− Vender varios');
	const entradaVarios = el('button', {
		type: 'button',
		class: 'flex-1 rounded-lg bg-marca-700 px-4 py-3 text-sm font-semibold text-white hover:bg-marca-800 sm:flex-none',
	}, '+ Entrada de varios');
	const lista = el('div', 'mt-4');
	const botonCategorias = el('button', {
		type: 'button',
		class: 'rounded-lg px-4 py-2.5 text-sm font-medium text-marca-700 ring-1 ring-marca-600 hover:bg-marca-50',
	}, 'Categorías');
	const categoria = filtroCategorias(() => cargar());

	contenedor.append(
		el('div', 'mb-4 flex gap-2', venderVarios, entradaVarios),
		el('div', 'flex flex-col gap-3 sm:flex-row sm:flex-wrap sm:items-center',
			buscador,
			categoria.nodo,
			el('label', 'inline-flex items-center gap-2 text-sm text-slate-700', soloBajo, 'Solo stock bajo'),
			gestiona && el('label', 'inline-flex items-center gap-2 text-sm text-slate-700', inactivos, 'Incluir inactivos'),
			gestiona && el('div', 'flex gap-2 sm:ml-auto', botonCategorias, nuevo)),
		lista);

	let peticion = 0;
	const cargar = async () => {
		const numero = ++peticion;
		const consulta = new URLSearchParams();
		if (buscador.value.trim()) {
			consulta.set('q', buscador.value.trim());
		}
		if (soloBajo.checked) {
			consulta.set('stockBajo', 'true');
		}
		if (gestiona && inactivos.checked) {
			consulta.set('incluirInactivos', 'true');
		}
		try {
			const productos = await api(`/api/productos?${consulta}`);
			if (numero === peticion) { // ignore answers to older searches
				const filtrando = Boolean(buscador.value.trim()) || soloBajo.checked || Boolean(categoria.nodo.value);
				pintarLista(lista, productos.filter(categoria.coincide), cargar, { gestiona, filtrando });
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
	soloBajo.addEventListener('change', cargar);
	inactivos.addEventListener('change', cargar);
	nuevo.addEventListener('click', () => abrirFormularioProducto(null, cargar));
	botonCategorias.addEventListener('click', () => abrirCategorias(categoria.recargar));
	venderVarios.addEventListener('click', () => abrirPedido('SALIDA', cargar));
	entradaVarios.addEventListener('click', () => abrirPedido('ENTRADA', cargar));

	lista.append(el('p', 'text-sm text-slate-500', 'Cargando…'));
	cargar();
}

function pintarLista(lista, productos, recargar, { gestiona, filtrando }) {
	if (productos.length === 0) {
		let texto = 'No hay productos que coincidan.';
		if (!filtrando) {
			texto = gestiona
				? 'Todavía no hay productos. Pulse «+ Nuevo producto» para crear el primero.'
				: 'Todavía no hay productos. Un administrador tiene que crearlos.';
		}
		lista.replaceChildren(el('p', 'rounded-xl bg-white px-4 py-6 text-center text-sm text-slate-500 ring-1 ring-slate-200',
			texto));
		return;
	}
	const bajos = productos.filter((p) => p.stockBajo && p.activo).length;
	lista.replaceChildren(
		bajos > 0 && el('p', 'mb-3 text-sm text-amber-800',
			bajos === 1 ? '1 producto con stock bajo.' : `${bajos} productos con stock bajo.`),
		el('ul', 'grid gap-3 lg:grid-cols-2', ...productos.map((p) => tarjetaProducto(p, recargar, gestiona))));
}

function tarjetaProducto(p, recargar, gestiona) {
	const entrada = el('button', {
		type: 'button',
		class: 'flex-1 rounded-lg bg-marca-700 px-3 py-2 text-sm font-semibold text-white hover:bg-marca-800 sm:flex-none',
	}, '+ Entrada');
	const salida = el('button', {
		type: 'button',
		class: 'flex-1 rounded-lg bg-slate-800 px-3 py-2 text-sm font-semibold text-white hover:bg-slate-900 disabled:cursor-not-allowed disabled:opacity-40 sm:flex-none',
		disabled: p.stockActual === 0,
		title: p.stockActual === 0 ? 'Sin stock' : null,
	}, '− Salida');
	entrada.addEventListener('click', () => abrirMovimiento(p, 'ENTRADA', recargar));
	salida.addEventListener('click', () => abrirMovimiento(p, 'SALIDA', recargar));
	const editar = gestiona && el('button', {
		type: 'button',
		class: 'ml-auto rounded-lg px-3 py-1.5 text-sm font-medium text-marca-700 ring-1 ring-marca-600 hover:bg-marca-50',
	}, 'Editar');
	if (editar) {
		editar.addEventListener('click', () => abrirFormularioProducto(p, recargar));
	}

	return el('li', `rounded-2xl bg-white p-4 shadow-sm ring-1 ${p.stockBajo && p.activo ? 'ring-amber-300' : 'ring-slate-200'} ${p.activo ? '' : 'opacity-70'}`,
		el('div', 'flex items-start justify-between gap-3',
			miniatura(p),
			el('div', 'min-w-0 flex-1',
				el('p', 'font-semibold text-slate-900', p.nombre),
				el('p', 'text-xs text-slate-500', p.codigoSku, p.categoria ? ` · ${p.categoria}` : '', p.presentacion ? ` · ${p.presentacion}` : ''),
				!p.activo && el('span', 'mt-1 inline-block rounded-full bg-red-50 px-2 py-0.5 text-xs text-red-700 ring-1 ring-red-200', 'Inactivo')),
			el('div', 'shrink-0 text-right',
				el('p', `text-2xl font-bold leading-none ${p.stockBajo ? 'text-amber-700' : 'text-slate-900'}`, p.stockActual),
				el('p', 'mt-1 text-xs text-slate-500', `mín. ${p.stockMinimo}`))),
		p.stockBajo && p.activo && el('p', 'mt-2 inline-block rounded-full bg-amber-50 px-2.5 py-1 text-xs font-medium text-amber-800 ring-1 ring-amber-200',
			p.stockActual === 0 ? 'Sin stock' : 'Stock bajo'),
		el('div', 'mt-3 flex flex-wrap items-center gap-2',
			// An inactive product cannot move stock (the server refuses it): reactivate it first.
			p.activo && entrada, p.activo && salida,
			el('a', { href: `#/kardex?producto=${encodeURIComponent(p.id)}`, class: 'px-2 py-2 text-sm font-medium text-marca-700 hover:underline' },
				'Ver kardex'),
			editar));
}

// --- new / edit product window ----------------------------------------------

const NOMBRE_MAXIMO = 150;
const PRESENTACION_MAXIMO = 100;
const STOCK_MINIMO_MAXIMO = 1_000_000;

/** Same limits as the server DTOs. Returns {campo, mensaje} for the first problem, or null. */
export function validarProducto(datos) {
	if (!datos.nombre) {
		return { campo: 'nombre', mensaje: 'Escriba el nombre del producto.' };
	}
	if (datos.nombre.length > NOMBRE_MAXIMO) {
		return { campo: 'nombre', mensaje: `El nombre es demasiado largo (máximo ${NOMBRE_MAXIMO} letras).` };
	}
	if (datos.presentacion && datos.presentacion.length > PRESENTACION_MAXIMO) {
		return { campo: 'presentacion', mensaje: `La presentación es demasiado larga (máximo ${PRESENTACION_MAXIMO} letras).` };
	}
	if (!Number.isInteger(datos.stockMinimo) || datos.stockMinimo < 0 || datos.stockMinimo > STOCK_MINIMO_MAXIMO) {
		return { campo: 'stockMinimo', mensaje: 'El stock mínimo debe ser un número entero entre 0 y 1.000.000.' };
	}
	return null;
}

/**
 * Opens the window to create a product ({@code producto} null) or edit one.
 * Never changes the stock: that only happens with "+ Entrada" / "− Salida".
 */
function abrirFormularioProducto(producto, alTerminar) {
	const editando = Boolean(producto);
	const campo = (id, etiqueta, control, ayuda) => el('div', null,
		el('label', { for: id, class: 'block text-sm font-medium text-slate-700' }, ...etiqueta),
		control,
		ayuda && el('p', 'mt-1 text-xs text-slate-500', ayuda));

	const nombre = el('input', {
		id: 'prd-nombre', type: 'text', maxlength: NOMBRE_MAXIMO, required: true, autocomplete: 'off', class: CLASE_CAMPO,
		placeholder: 'Ej.: Jabón líquido para trastes',
	});
	const presentacion = el('input', {
		id: 'prd-presentacion', type: 'text', maxlength: PRESENTACION_MAXIMO, autocomplete: 'off', class: CLASE_CAMPO,
		placeholder: 'Ej.: Galón, Caja de 12 u., Bolsa 1 kg',
	});
	const stockMinimo = el('input', {
		id: 'prd-minimo', type: 'number', inputmode: 'numeric', min: 0, max: STOCK_MINIMO_MAXIMO, step: 1, required: true,
		class: CLASE_CAMPO,
	});
	const activo = el('input', { id: 'prd-activo', type: 'checkbox', class: 'h-4 w-4 accent-marca-700' });

	const categoria = el('select', { id: 'prd-categoria', class: CLASE_CAMPO },
		el('option', { value: '' }, producto?.categoriaId ? '' : 'Elija una categoría'));
	const campoCategoria = campo('prd-categoria', ['Categoría'], categoria,
		producto && !producto.categoriaId ? 'Al elegirla, el producto recibe su código nuevo, una sola vez.' : null);
	campoCategoria.hidden = true;
	api('/api/categorias').then((categorias) => {
		categoria.append(...categorias.map((c) => el('option', { value: c.id }, `${c.nombre} (${c.prefijo})`)));
		categoria.value = producto?.categoriaId ? String(producto.categoriaId) : '';
		if (producto?.categoriaId) {
			categoria.options[0].remove();
		}
		campoCategoria.hidden = categorias.length === 0;
	}).catch(() => {});

	// Photo: undefined = unchanged, null = remove, text = new one.
	let foto;
	const archivo = el('input', { id: 'prd-foto', type: 'file', accept: 'image/*', class: 'mt-1 block w-full text-sm text-slate-700' });
	const vista = el('img', { alt: 'Foto del producto', class: 'mt-2 h-32 w-32 rounded-lg object-cover' });
	const quitarFoto = el('button', { type: 'button', class: 'mt-1 block text-sm font-medium text-red-700 hover:underline' }, 'Quitar foto');
	const mostrarFoto = (datos) => {
		vista.hidden = !datos;
		quitarFoto.hidden = !datos;
		if (datos) {
			vista.src = datos;
		}
	};
	mostrarFoto(null);
	if (producto?.imagenVersion) {
		api(`/api/productos/${encodeURIComponent(producto.id)}/imagen`)
			.then((r) => { if (foto === undefined) { mostrarFoto(r.datos); } })
			.catch(() => {});
	}
	archivo.addEventListener('change', async () => {
		if (!archivo.files[0]) {
			return;
		}
		try {
			foto = await reducirFoto(archivo.files[0]);
			mostrarFoto(foto);
		} catch (e) {
			avisar(e.message);
		}
	});
	quitarFoto.addEventListener('click', () => {
		foto = null;
		archivo.value = '';
		mostrarFoto(null);
	});

	nombre.value = producto?.nombre ?? '';
	presentacion.value = producto?.presentacion ?? '';
	stockMinimo.value = producto?.stockMinimo ?? 0;
	activo.checked = producto?.activo ?? true;

	const error = el('p', { class: 'rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700', role: 'alert', hidden: true });
	const guardar = el('button', {
		type: 'submit',
		class: 'rounded-lg bg-marca-700 px-4 py-2.5 text-sm font-semibold text-white hover:bg-marca-800 disabled:opacity-50',
	}, editando ? 'Guardar cambios' : 'Crear producto');
	const cancelar = el('button', {
		type: 'button', class: 'rounded-lg px-4 py-2.5 text-sm font-medium text-slate-600 hover:bg-slate-100',
	}, 'Cancelar');

	const formulario = el('form', { class: 'space-y-4 p-5', novalidate: true },
		el('div', null,
			el('h2', 'text-lg font-semibold text-slate-900', editando ? 'Editar producto' : 'Nuevo producto'),
			el('p', 'text-sm text-slate-500', editando
				? `${producto.codigoSku} · el código no cambia. Stock actual: ${producto.stockActual} (se cambia con + Entrada / − Salida).`
				: 'El código se asigna al guardar, según la categoría. Empieza con stock 0: después cargue las existencias con «+ Entrada».')),
		campo('prd-nombre', ['Nombre'], nombre),
		campoCategoria,
		el('div', null,
			el('label', { for: 'prd-foto', class: 'block text-sm font-medium text-slate-700' }, 'Foto', el('span', 'font-normal text-slate-400', ' (opcional)')),
			archivo, vista, quitarFoto),
		campo('prd-presentacion', ['Presentación', el('span', 'font-normal text-slate-400', ' (opcional)')], presentacion),
		campo('prd-minimo', ['Stock mínimo'], stockMinimo,
			'Cuando el stock llegue a este número o menos, el producto sale como «Stock bajo». 0 = sin aviso.'),
		editando && el('label', 'flex items-start gap-2 text-sm text-slate-700', activo,
			el('span', null, 'Producto activo',
				el('span', 'block text-xs text-slate-500',
					'Si lo desactiva, deja de salir en la lista y no se pueden registrar movimientos. Su kardex se conserva.'))),
		error,
		el('div', 'flex justify-end gap-2', cancelar, guardar));

	const dialogo = el('dialog', {
		class: 'm-auto max-h-[calc(100dvh-2rem)] w-[calc(100%-2rem)] max-w-md overflow-y-auto rounded-2xl bg-white p-0 shadow-xl backdrop:bg-slate-900/50',
		'aria-label': editando ? `Editar ${producto.nombre}` : 'Nuevo producto',
	}, formulario);

	cancelar.addEventListener('click', () => dialogo.close());
	dialogo.addEventListener('close', () => dialogo.remove());

	formulario.addEventListener('submit', async (evento) => {
		evento.preventDefault();
		const datos = {
			nombre: nombre.value.trim(),
			presentacion: presentacion.value.trim() || null,
			stockMinimo: stockMinimo.value.trim() === '' ? Number.NaN : Number(stockMinimo.value),
		};
		if (editando) {
			datos.activo = activo.checked;
		}
		datos.categoriaId = categoria.value ? Number(categoria.value) : null;
		if (!editando && !campoCategoria.hidden && !datos.categoriaId) {
			error.textContent = 'Elija la categoría del producto.';
			error.hidden = false;
			categoria.focus();
			return;
		}
		const problema = validarProducto(datos);
		if (problema) {
			error.textContent = problema.mensaje;
			error.hidden = false;
			({ nombre, presentacion, stockMinimo })[problema.campo]?.focus();
			return;
		}

		guardar.disabled = true;
		error.hidden = true;
		try {
			const guardado = await api(editando ? `/api/productos/${encodeURIComponent(producto.id)}` : '/api/productos', {
				method: editando ? 'PUT' : 'POST',
				body: datos,
			});
			let avisoFoto = '';
			if (foto !== undefined && (foto || producto?.imagenVersion)) {
				try {
					await api(`/api/productos/${encodeURIComponent(guardado.id)}/imagen`,
						foto ? { method: 'PUT', body: { datos: foto } } : { method: 'DELETE' });
				} catch (e) {
					avisoFoto = ` La foto no se guardó: ${e.message}`;
				}
			}
			dialogo.close();
			avisar(editando
				? `Producto actualizado: ${guardado.nombre} (${guardado.codigoSku}).${avisoFoto}`
				: `Producto creado: ${guardado.nombre} (${guardado.codigoSku}). Ahora cargue su stock con «+ Entrada».${avisoFoto}`);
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

// --- entry / exit window ------------------------------------------------------

const CLASE_CAMPO = 'mt-1 block w-full rounded-lg border border-slate-300 px-3 py-2.5 text-base focus:border-marca-600 focus:outline-none focus:ring-2 focus:ring-marca-600/30';

/**
 * Opens the window to record an ENTRADA or a SALIDA of {@code producto}.
 * On success it closes, shows a notice and calls {@code alTerminar}.
 */
function abrirMovimiento(producto, tipo, alTerminar) {
	const esSalida = tipo === 'SALIDA';
	let cliente = null;

	const cantidad = el('input', {
		type: 'number', inputmode: 'numeric', min: 1, max: 1000000, step: 1, required: true,
		id: 'mov-cantidad', class: CLASE_CAMPO,
	});
	const motivo = el('input', {
		type: 'text', maxlength: 255, id: 'mov-motivo', class: CLASE_CAMPO,
		placeholder: esSalida ? 'Ej.: Venta' : 'Ej.: Compra a proveedor',
	});
	const vistaPrevia = el('div', { class: 'rounded-xl bg-slate-50 px-4 py-3 text-sm', 'aria-live': 'polite' });
	const error = el('p', { class: 'rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700', role: 'alert', hidden: true });
	const guardar = el('button', {
		type: 'submit',
		class: `rounded-lg px-4 py-2.5 text-sm font-semibold text-white disabled:opacity-50 ${esSalida ? 'bg-slate-800 hover:bg-slate-900' : 'bg-marca-700 hover:bg-marca-800'}`,
	}, esSalida ? 'Registrar salida' : 'Registrar entrada');
	const cancelar = el('button', {
		type: 'button', class: 'rounded-lg px-4 py-2.5 text-sm font-medium text-slate-600 hover:bg-slate-100',
	}, 'Cancelar');

	const selectorCliente = esSalida ? crearSelectorCliente((c) => { cliente = c; actualizar(); }) : null;

	const formulario = el('form', { class: 'space-y-4 p-5', novalidate: true },
		el('div', null,
			el('h2', 'text-lg font-semibold text-slate-900', esSalida ? '− Salida' : '+ Entrada'),
			el('p', 'text-sm text-slate-600', producto.nombre, ' ',
				el('span', 'text-slate-400', `(${producto.codigoSku}${producto.presentacion ? ` · ${producto.presentacion}` : ''})`))),
		el('div', null, el('label', { for: 'mov-cantidad', class: 'block text-sm font-medium text-slate-700' }, 'Cantidad'), cantidad),
		selectorCliente?.nodo,
		el('div', null,
			el('label', { for: 'mov-motivo', class: 'block text-sm font-medium text-slate-700' },
				'Motivo ', el('span', 'font-normal text-slate-400', '(opcional)')),
			motivo),
		vistaPrevia,
		error,
		el('div', 'flex justify-end gap-2', cancelar, guardar));

	const dialogo = el('dialog', {
		class: 'm-auto w-[calc(100%-2rem)] max-w-md rounded-2xl bg-white p-0 shadow-xl backdrop:bg-slate-900/50',
		'aria-label': `${esSalida ? 'Salida' : 'Entrada'} de ${producto.nombre}`,
	}, formulario);

	function actualizar() {
		const n = Number.parseInt(cantidad.value, 10);
		const valida = Number.isInteger(n) && n >= 1 && n <= 1_000_000;
		const resultado = valida ? producto.stockActual + (esSalida ? -n : n) : null;
		const sinStock = esSalida && resultado !== null && resultado < 0;

		const lineas = [el('p', null, 'Stock: ',
			el('b', null, producto.stockActual), ' → ',
			el('b', sinStock ? 'text-red-700' : 'text-slate-900', resultado ?? '…'))];
		if (sinStock) {
			lineas.push(el('p', 'mt-1 text-red-700', `No alcanza: solo hay ${producto.stockActual} en stock.`));
		} else if (resultado !== null && resultado <= producto.stockMinimo) {
			lineas.push(el('p', 'mt-1 text-amber-800', `Quedará en stock bajo (mínimo ${producto.stockMinimo}).`));
		}
		if (cliente) {
			const fecha = sumarDias(hoyHonduras(), cliente.frecuenciaRecompraDias);
			lineas.push(el('p', 'mt-1 text-slate-600',
				`Próxima recompra de ${cliente.nombre}: ${fechaCorta(fecha)} (en ${cliente.frecuenciaRecompraDias} días).`));
		}
		vistaPrevia.replaceChildren(...lineas);
		guardar.disabled = !valida || sinStock;
	}

	cantidad.addEventListener('input', actualizar);
	cancelar.addEventListener('click', () => dialogo.close());
	dialogo.addEventListener('close', () => dialogo.remove());

	formulario.addEventListener('submit', async (evento) => {
		evento.preventDefault();
		if (guardar.disabled) {
			return;
		}
		guardar.disabled = true;
		error.hidden = true;
		const venta = selectorCliente ? await selectorCliente.prepararVenta() : { clienteNuevo: null };
		if (!venta) {
			guardar.disabled = false;
			return;
		}
		try {
			const movimiento = await api('/api/inventario/movimientos', {
				method: 'POST',
				body: {
					productoId: producto.id,
					clienteId: cliente?.id ?? null,
					clienteNuevo: venta.clienteNuevo,
					tipoMovimiento: tipo,
					cantidad: Number.parseInt(cantidad.value, 10),
					motivo: motivo.value.trim() || null,
				},
			});
			dialogo.close();
			avisar(`${esSalida ? 'Salida' : 'Entrada'} registrada: ${movimiento.producto}. Stock: ${movimiento.stockResultante}.`);
			alTerminar();
		} catch (e) {
			error.textContent = e.message;
			error.hidden = false;
			guardar.disabled = false;
		}
	});

	document.body.append(dialogo);
	actualizar();
	dialogo.showModal();
	cantidad.focus();
}

/**
 * Optional customer for a SALIDA: type part of the name, phone or CLI code
 * and pick from the list. With a customer the sale starts their repurchase cycle.
 * Also used by the multi-product window (pedido.js).
 *
 * @param {(cliente: object|null) => void} alCambiar
 */
export function crearSelectorCliente(alCambiar) {
	const buscador = el('input', {
		type: 'search', id: 'mov-cliente', autocomplete: 'off', class: CLASE_CAMPO,
		placeholder: 'Nombre, teléfono o CLI-0001',
	});
	const resultados = el('ul', 'mt-1 max-h-48 overflow-y-auto rounded-lg ring-1 ring-slate-200', );
	resultados.hidden = true;
	const elegido = el('div', 'mt-1 flex items-center justify-between gap-2 rounded-lg bg-marca-50 px-3 py-2 text-sm ring-1 ring-marca-100');
	elegido.hidden = true;

	const elegir = (cliente) => {
		resultados.hidden = true;
		if (cliente) {
			const quitar = el('button', { type: 'button', class: 'text-xs font-medium text-marca-700 hover:underline' }, 'Quitar');
			quitar.addEventListener('click', () => elegir(null));
			elegido.replaceChildren(
				el('span', 'min-w-0 truncate text-marca-900', el('b', null, cliente.nombre), ` (${cliente.codigoCliente})`),
				quitar);
		}
		elegido.hidden = !cliente;
		buscador.hidden = Boolean(cliente);
		buscador.value = '';
		nuevo.hidden = Boolean(cliente);
		alCambiar(cliente);
		if (!cliente) {
			buscador.focus();
		}
	};

	// "+ Cliente nuevo" swaps the search for a short card; the customer is saved with the sale.
	const nuevo = el('button', { type: 'button', class: 'mt-1 rounded-lg px-3 py-2 text-sm font-medium text-marca-700 hover:bg-marca-50' }, '+ Cliente nuevo');
	const hueco = el('div', null);
	let ficha = null;
	const cerrarFicha = (cliente) => {
		ficha = null;
		hueco.replaceChildren();
		buscador.hidden = false;
		elegir(cliente);
	};
	// What the sale window needs to announce the next repurchase of a customer not saved yet.
	const provisional = (nombre) => alCambiar(nombre ? { nombre, frecuenciaRecompraDias: 30 } : null);
	nuevo.addEventListener('click', () => {
		clearTimeout(espera);
		peticion += 1;
		const texto = buscador.value.trim();
		buscador.hidden = true;
		resultados.hidden = true;
		nuevo.hidden = true;
		ficha = fichaClienteNuevo(texto, cerrarFicha, provisional, () => cerrarFicha(null));
		hueco.replaceChildren(ficha.nodo);
		ficha.nodo.querySelector('input').focus();
		provisional(ficha.nodo.querySelector('input').value);
	});

	// Enter in the customer search must not submit the whole movement by mistake.
	buscador.addEventListener('keydown', (evento) => {
		if (evento.key === 'Enter') {
			evento.preventDefault();
		}
	});

	let espera = null;
	let peticion = 0;
	buscador.addEventListener('input', () => {
		clearTimeout(espera);
		const texto = buscador.value.trim();
		if (!texto) {
			resultados.hidden = true;
			return;
		}
		espera = setTimeout(async () => {
			const numero = ++peticion;
			let clientes;
			try {
				clientes = await api(`/api/clientes?q=${encodeURIComponent(texto)}`);
			} catch (error) {
				clientes = null;
				resultados.replaceChildren(el('li', 'px-3 py-2 text-sm text-red-700', error.message));
			}
			if (numero !== peticion) {
				return;
			}
			if (clientes) {
				const opciones = clientes.length === 0
					? [el('li', 'px-3 py-2 text-sm text-slate-500', 'Ningún cliente coincide.')]
					: clientes.slice(0, 8).map((c) => {
						const opcion = el('button', { type: 'button', class: 'block w-full px-3 py-2 text-left text-sm hover:bg-slate-50' },
							el('span', 'font-medium text-slate-900', c.nombre), ' ',
							el('span', 'text-xs text-slate-500', `${c.codigoCliente}${c.telefono ? ` · ${c.telefono}` : ''}`));
						opcion.addEventListener('click', () => elegir(c));
						return el('li', null, opcion);
					});
				resultados.replaceChildren(...opciones);
			}
			resultados.hidden = false;
		}, ESPERA_BUSQUEDA_MS);
	});

	const nodo = el('div', null,
		el('label', { for: 'mov-cliente', class: 'block text-sm font-medium text-slate-700' },
			'Cliente ', el('span', 'font-normal text-slate-400', '(opcional: activa su recordatorio de recompra)')),
		buscador, elegido, resultados, nuevo, hueco);
	/** Before saving a sale: {clienteNuevo} (null without a card), or null when the card needs fixing. */
	const prepararVenta = async () => {
		if (!ficha) {
			return { clienteNuevo: null };
		}
		const clienteNuevo = await ficha.revisar();
		return clienteNuevo && { clienteNuevo };
	};
	return { nodo, prepararVenta };
}
