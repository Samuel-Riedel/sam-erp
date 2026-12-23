/**
 * Inventario: products with search and counters (all, low, sold out). "+ Stock"
 * on each row; tapping the product opens its card with every other action
 * (manual exit, edit, history). ADMIN and SUPER_USER also create products
 * ("+ Nuevo"), optionally with their initial stock, which the server records
 * in the kardex (rule 3). "+ Recibir stock" opens pedido.js.
 *
 * The preview is only a help: the server checks the stock again inside a
 * locked transaction (business rule 2), so two phones can never take the
 * stock below zero.
 */

import { api } from './api.js';
import { abrirCategorias, pastillasCategorias } from './categorias.js';
import { avisar, el, notaPlegable } from './dom.js';
import { fichaClienteNuevo } from './cliente-nuevo.js';
import { foto as fotoProducto, miniatura, reducirFoto } from './fotos.js';
import { abrirPedido, filtrarProductos } from './pedido.js';

const ESPERA_BUSQUEDA_MS = 250;

/** Same as the server: only ADMIN (and SUPER_USER, above it) create and edit products. */
export function puedeGestionarProductos(rol) {
	return rol === 'ADMIN' || rol === 'SUPER_USER';
}

/** 'agotado', 'bajo' (some left, at or below the minimum) or 'bien'. */
export function estadoStock(p) {
	if (p.stockActual === 0) {
		return 'agotado';
	}
	return p.stockBajo ? 'bajo' : 'bien';
}

const COLOR_STOCK = { agotado: 'text-red-700', bajo: 'text-amber-700', bien: 'text-marca-800' };

const FILTROS = [
	{ id: 'todos', texto: 'Todos', color: 'bg-marca-50 text-marca-800 ring-marca-100', activo: 'bg-marca-700 text-white ring-marca-700' },
	{ id: 'bajo', texto: 'Bajo', color: 'bg-amber-50 text-amber-800 ring-amber-200', activo: 'bg-amber-600 text-white ring-amber-600' },
	{ id: 'agotado', texto: 'Agotados', color: 'bg-red-50 text-red-700 ring-red-200', activo: 'bg-red-700 text-white ring-red-700' },
];

/**
 * @param {HTMLElement} contenedor
 * @param {{rol: string}} actual the logged-in account
 * @param {URLSearchParams} [parametros] filtro=bajo or filtro=agotados
 */
export function pintarInventario(contenedor, actual, parametros) {
	const gestiona = puedeGestionarProductos(actual?.rol);
	let filtro = { bajo: 'bajo', agotado: 'agotado', agotados: 'agotado' }[parametros?.get('filtro')] ?? 'todos';
	let productos = null;
	let elegido = null; // product shown in the side panel (wide screens)
	const pantallaAncha = window.matchMedia('(min-width: 1024px)');

	const recibir = el('button', {
		type: 'button',
		class: 'min-h-11 flex-1 rounded-xl bg-white px-4 text-sm font-semibold text-marca-700 ring-1 ring-marca-600 hover:bg-marca-50 sm:flex-none',
	}, '+ Recibir stock');
	const nuevo = gestiona && el('button', {
		type: 'button', class: 'min-h-11 flex-1 rounded-xl bg-marca-700 px-4 text-sm font-semibold text-white hover:bg-marca-800 sm:flex-none',
	}, '+ Nuevo');
	const buscador = el('input', {
		type: 'search', autocomplete: 'off', placeholder: 'Buscar producto...', 'aria-label': 'Buscar producto',
		class: 'h-11 w-full min-w-0 rounded-full border border-slate-300 bg-white px-4 text-base focus:border-marca-600 focus:outline-none focus:ring-2 focus:ring-marca-600/30 lg:w-72',
	});
	const contadores = el('div', { class: 'flex flex-wrap gap-2', role: 'group', 'aria-label': 'Filtrar por stock' });
	const categoria = pastillasCategorias(() => pintar());
	const inactivos = el('input', { type: 'checkbox', class: 'h-4 w-4 accent-marca-700' });
	const categorias = gestiona && el('button', { type: 'button', class: 'py-1 text-xs font-medium text-marca-700 hover:underline' }, 'Administrar categorías');

	const lista = el('div', 'min-w-0', el('p', 'text-sm text-slate-500', 'Cargando…'));
	const panel = el('aside', { class: 'hidden lg:sticky lg:top-20 lg:block', 'aria-label': 'Ficha del producto' });

	contenedor.append(
		el('div', 'mb-3 flex gap-2 sm:justify-end', recibir, nuevo),
		el('div', 'flex flex-col gap-2 lg:flex-row lg:flex-wrap lg:items-center lg:gap-3',
			buscador, contadores, el('div', 'min-w-0 lg:flex-1', categoria.nodo)),
		gestiona && el('div', 'mt-1 flex flex-wrap items-center justify-between gap-2',
			el('label', 'inline-flex items-center gap-2 py-1 text-xs text-slate-500', inactivos, 'Incluir inactivos'),
			categorias),
		el('div', 'mt-3 lg:grid lg:grid-cols-[minmax(0,1fr)_320px] lg:items-start lg:gap-4', lista, panel));

	const acciones = {
		entrada: (p) => abrirMovimiento(p, 'ENTRADA', cargar),
		ajuste: (p) => abrirMovimiento(p, 'SALIDA', cargar),
		editar: gestiona ? (p) => abrirFormularioProducto(p, cargar) : null,
	};

	function abrir(p) {
		if (pantallaAncha.matches) {
			elegido = p.id;
			pintar();
			return;
		}
		const cerrar = el('button', { type: 'button', class: 'min-h-11 w-full rounded-xl text-sm font-medium text-slate-600 hover:bg-slate-100' }, 'Cerrar');
		const dialogo = el('dialog', {
			class: 'm-0 mt-auto max-h-[90dvh] w-full max-w-none overflow-y-auto rounded-t-2xl bg-white p-0 shadow-xl backdrop:bg-slate-900/50 sm:m-auto sm:max-w-sm sm:rounded-2xl',
			'aria-label': p.nombre,
		});
		dialogo.append(el('div', 'space-y-2 p-5 pb-[calc(1.25rem+env(safe-area-inset-bottom))]',
			ficha(p, acciones, () => dialogo.close()), cerrar));
		cerrar.addEventListener('click', () => dialogo.close());
		dialogo.addEventListener('click', (evento) => { if (evento.target === dialogo) dialogo.close(); });
		dialogo.addEventListener('close', () => dialogo.remove());
		document.body.append(dialogo);
		dialogo.showModal();
	}

	function pintar() {
		if (!productos) {
			return;
		}
		// Counters follow the search and the category, so each shows what tapping it gives.
		const base = filtrarProductos(productos, buscador.value).filter(categoria.coincide);
		const cumple = (p, id) => id === 'todos' || (p.activo && estadoStock(p) === id);
		contadores.replaceChildren(...FILTROS.map((f) => {
			const boton = el('button', {
				type: 'button', 'aria-pressed': String(filtro === f.id),
				class: `min-h-10 rounded-full px-3 text-sm font-semibold ring-1 ${filtro === f.id ? f.activo : f.color}`,
			}, `${f.texto} (${base.filter((p) => cumple(p, f.id)).length})`);
			boton.addEventListener('click', () => {
				filtro = f.id;
				pintar();
			});
			return boton;
		}));

		const visibles = base.filter((p) => cumple(p, filtro));
		const actualElegido = visibles.find((p) => p.id === elegido);
		panel.replaceChildren(el('div', 'rounded-2xl bg-white p-4 shadow-sm ring-1 ring-slate-200',
			actualElegido ? ficha(actualElegido, acciones)
				: el('p', 'py-8 text-center text-sm text-slate-500', 'Toca un producto para ver su ficha.')));

		if (visibles.length === 0) {
			let texto = 'No hay productos que coincidan.';
			if (productos.length === 0) {
				texto = gestiona
					? 'Todavía no hay productos. Pulse «+ Nuevo» para crear el primero.'
					: 'Todavía no hay productos. Un administrador tiene que crearlos.';
			}
			lista.replaceChildren(el('p', 'rounded-2xl bg-white px-4 py-8 text-center text-sm text-slate-500 ring-1 ring-slate-200', texto));
			return;
		}
		lista.replaceChildren(
			el('div', 'hidden justify-between px-4 pb-1 text-xs font-medium uppercase tracking-wide text-slate-500 lg:flex',
				el('span', null, 'Producto'), el('span', null, 'Stock')),
			el('ul', 'space-y-2 lg:space-y-0 lg:divide-y lg:divide-slate-100 lg:overflow-hidden lg:rounded-2xl lg:bg-white lg:shadow-sm lg:ring-1 lg:ring-slate-200',
				...visibles.map((p) => fila(p, p.id === elegido, abrir, acciones))));
	}

	let peticion = 0;
	async function cargar() {
		const numero = ++peticion;
		try {
			const datos = await api(`/api/productos${gestiona && inactivos.checked ? '?incluirInactivos=true' : ''}`);
			if (numero === peticion) { // ignore answers to older requests
				productos = datos;
				pintar();
			}
		} catch (error) {
			if (numero === peticion) {
				lista.replaceChildren(el('p', { class: 'rounded-xl bg-red-50 px-4 py-3 text-sm text-red-700', role: 'alert' },
					error.message));
			}
		}
	}

	let espera = null;
	buscador.addEventListener('input', () => {
		clearTimeout(espera);
		espera = setTimeout(pintar, ESPERA_BUSQUEDA_MS);
	});
	inactivos.addEventListener('change', cargar);
	recibir.addEventListener('click', () => abrirPedido(cargar));
	if (gestiona) {
		nuevo.addEventListener('click', () => abrirFormularioProducto(null, cargar));
		categorias.addEventListener('click', () => abrirCategorias(categoria.recargar));
	}

	cargar();
}

const etiquetaStock = (p) => {
	if (!p.activo) {
		return el('span', 'rounded-full bg-slate-100 px-2 py-0.5 text-xs font-medium text-slate-600', 'Inactivo');
	}
	const estado = estadoStock(p);
	return estado !== 'bien' && el('span', `rounded-full px-2 py-0.5 text-xs font-medium ring-1 ${estado === 'agotado'
		? 'bg-red-50 text-red-700 ring-red-200' : 'bg-amber-50 text-amber-800 ring-amber-200'}`,
	estado === 'agotado' ? 'Agotado' : 'Stock bajo');
};

const detalle = (p) => [p.codigoSku, p.presentacion].filter(Boolean).join(' · ');

/** A card on phones, a table row on wide screens. Tapping anywhere but "+ Stock" opens the product. */
function fila(p, seleccionada, abrir, acciones) {
	const ver = el('button', {
		type: 'button',
		// The ::after covers the whole row, so the number and the margins open it too.
		class: 'flex min-w-0 flex-1 items-center gap-3 text-left after:absolute after:inset-0',
	},
	miniatura(p),
	el('span', 'block min-w-0 flex-1',
		el('span', 'block break-words text-sm font-semibold text-slate-900', p.nombre),
		el('span', 'block text-xs text-slate-500', detalle(p), p.categoria
			? el('span', 'hidden lg:inline', ` · ${p.categoria}`) : null),
		el('span', 'mt-1 block empty:hidden', etiquetaStock(p))));
	ver.addEventListener('click', () => abrir(p));

	const sumar = el('button', {
		type: 'button', 'aria-label': `Sumar stock a ${p.nombre}`,
		class: 'relative z-[1] min-h-10 whitespace-nowrap rounded-lg bg-white px-3 text-sm font-semibold text-marca-700 ring-1 ring-marca-600 hover:bg-marca-50',
	}, '+ Stock');
	sumar.addEventListener('click', () => acciones.entrada(p));

	return el('li', `relative flex items-center gap-3 rounded-2xl p-3 ring-1 ring-slate-200 lg:rounded-none lg:ring-0 ${seleccionada ? 'bg-white lg:bg-marca-50' : 'bg-white'} ${p.activo ? '' : 'opacity-60'}`,
		ver,
		el('div', 'flex shrink-0 flex-col items-end gap-1.5 lg:flex-row lg:items-center lg:gap-4',
			el('span', `text-2xl font-bold leading-none ${COLOR_STOCK[estadoStock(p)]}`, p.stockActual),
			// An inactive product cannot move stock (the server refuses it).
			p.activo && sumar));
}

/** The product with all its actions: side panel on wide screens, sheet on phones. */
function ficha(p, acciones, cerrar = () => {}) {
	const boton = (texto, accion, clases) => {
		const b = el('button', { type: 'button', class: `min-h-11 w-full rounded-xl px-3 text-sm font-semibold ${clases}` }, texto);
		b.addEventListener('click', () => {
			cerrar();
			accion(p);
		});
		return b;
	};
	const SUAVE = 'bg-white text-slate-700 ring-1 ring-slate-300 hover:bg-slate-50';
	const historial = boton('Ver historial (Kardex)', () => { location.hash = `#/kardex?producto=${encodeURIComponent(p.id)}`; }, SUAVE);

	return el('div', 'space-y-3',
		el('div', 'flex items-start gap-3',
			fotoProducto(p, 'h-20 w-20 shrink-0', 'text-xl'),
			el('div', 'min-w-0 flex-1',
				el('h2', 'break-words text-lg font-semibold text-slate-900', p.nombre),
				el('p', 'text-xs text-slate-500', detalle(p), p.categoria ? ` · ${p.categoria}` : ''),
				el('p', 'mt-1 empty:hidden', etiquetaStock(p)))),
		el('p', 'flex items-baseline gap-2',
			el('span', `text-3xl font-bold ${COLOR_STOCK[estadoStock(p)]}`, p.stockActual),
			el('span', 'text-sm text-slate-500', `en stock · mínimo ${p.stockMinimo}`)),
		p.activo && boton('+ Sumar stock', acciones.entrada, 'bg-marca-700 text-white hover:bg-marca-800'),
		p.activo && p.stockActual > 0 && boton('Ajuste / salida manual', acciones.ajuste, SUAVE),
		el('div', 'flex flex-col gap-2', acciones.editar && boton('Editar', acciones.editar, SUAVE), historial));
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
	if (datos.stockInicial !== undefined && (!Number.isInteger(datos.stockInicial)
		|| datos.stockInicial < 0 || datos.stockInicial > STOCK_MINIMO_MAXIMO)) {
		return { campo: 'stockInicial', mensaje: 'El stock inicial debe ser un número entero entre 0 y 1.000.000.' };
	}
	return null;
}

/**
 * Opens the window to create a product ({@code producto} null) or edit one.
 * Editing never changes the stock; a new product may bring its initial stock.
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
	const stockInicial = el('input', {
		id: 'prd-inicial', type: 'number', inputmode: 'numeric', min: 0, max: STOCK_MINIMO_MAXIMO, step: 1, class: CLASE_CAMPO,
	});
	stockInicial.value = '0';
	stockInicial.addEventListener('focus', () => stockInicial.select());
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
				? `${producto.codigoSku} · el código no cambia. Stock actual: ${producto.stockActual} (se cambia con «+ Stock», «Vender» o un ajuste).`
				: 'El código se asigna al guardar, según la categoría.')),
		campo('prd-nombre', ['Nombre'], nombre),
		campoCategoria,
		el('div', null,
			el('label', { for: 'prd-foto', class: 'block text-sm font-medium text-slate-700' }, 'Foto', el('span', 'font-normal text-slate-400', ' (opcional)')),
			archivo, vista, quitarFoto),
		campo('prd-presentacion', ['Presentación', el('span', 'font-normal text-slate-400', ' (opcional)')], presentacion),
		!editando && campo('prd-inicial', ['Stock inicial', el('span', 'font-normal text-slate-400', ' (opcional)')], stockInicial,
			'Las unidades que ya tiene. Queda anotado en el historial como «Stock inicial».'),
		campo('prd-minimo', ['Stock mínimo'], stockMinimo,
			'Cuando el stock llegue a este número o menos, el producto sale como «Stock bajo». 0 = sin aviso.'),
		editando && el('label', 'flex items-start gap-2 text-sm text-slate-700', activo,
			el('span', null, 'Producto activo',
				el('span', 'block text-xs text-slate-500',
					'Si lo desactiva, deja de salir en la lista y no se pueden registrar movimientos. Su historial se conserva.'))),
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
		} else {
			// Empty means none; a half-typed number is caught by validarProducto.
			datos.stockInicial = stockInicial.validity.badInput ? Number.NaN : Number(stockInicial.value || 0);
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
			({ nombre, presentacion, stockMinimo, stockInicial })[problema.campo]?.focus();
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
				: `Producto creado: ${guardado.nombre} (${guardado.codigoSku}), stock ${guardado.stockActual}.${avisoFoto}`);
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
 * Opens the window to add stock ('ENTRADA') or to take it out by hand ('SALIDA':
 * breakage, own use, a wrong count). Sales are made in "Nueva venta".
 * On success it closes, shows a notice and calls {@code alTerminar}.
 */
function abrirMovimiento(producto, tipo, alTerminar) {
	const esAjuste = tipo === 'SALIDA';
	const AJUSTE = 'Ajuste manual';

	const cantidad = el('input', {
		type: 'number', inputmode: 'numeric', min: 1, max: 1000000, step: 1, required: true,
		id: 'mov-cantidad', class: CLASE_CAMPO,
	});
	const motivo = el('input', {
		type: 'text', maxlength: 255 - AJUSTE.length - 2, id: 'mov-motivo', class: CLASE_CAMPO, 'aria-label': 'Nota (opcional)',
		placeholder: esAjuste ? 'Ej.: Envase roto' : 'Ej.: Compra a proveedor',
	});
	const vistaPrevia = el('div', { class: 'rounded-xl bg-slate-50 px-4 py-3 text-sm', 'aria-live': 'polite' });
	const error = el('p', { class: 'rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700', role: 'alert', hidden: true });
	const guardar = el('button', {
		type: 'submit',
		class: 'rounded-lg bg-marca-700 px-4 py-2.5 text-sm font-semibold text-white hover:bg-marca-800 disabled:opacity-50',
	}, esAjuste ? 'Registrar salida' : 'Guardar stock');
	const cancelar = el('button', {
		type: 'button', class: 'rounded-lg px-4 py-2.5 text-sm font-medium text-slate-600 hover:bg-slate-100',
	}, 'Cancelar');
	const titulo = esAjuste ? 'Ajuste / salida manual' : 'Sumar stock';

	const formulario = el('form', { class: 'space-y-4 p-5', novalidate: true },
		el('div', null,
			el('h2', 'text-lg font-semibold text-slate-900', titulo),
			el('p', 'text-sm text-slate-600', producto.nombre, ' ',
				el('span', 'text-slate-400', `(${detalle(producto)})`))),
		el('div', null, el('label', { for: 'mov-cantidad', class: 'block text-sm font-medium text-slate-700' }, 'Cantidad'), cantidad),
		notaPlegable(motivo),
		vistaPrevia,
		error,
		el('div', 'flex justify-end gap-2', cancelar, guardar));

	const dialogo = el('dialog', {
		class: 'm-auto w-[calc(100%-2rem)] max-w-md rounded-2xl bg-white p-0 shadow-xl backdrop:bg-slate-900/50',
		'aria-label': `${titulo}: ${producto.nombre}`,
	}, formulario);

	function actualizar() {
		const n = Number.parseInt(cantidad.value, 10);
		const valida = Number.isInteger(n) && n >= 1 && n <= 1_000_000;
		const resultado = valida ? producto.stockActual + (esAjuste ? -n : n) : null;
		const sinStock = esAjuste && resultado !== null && resultado < 0;

		const lineas = [el('p', null, 'Stock: ',
			el('b', null, producto.stockActual), ' → ',
			el('b', sinStock ? 'text-red-700' : 'text-slate-900', resultado ?? '…'))];
		if (sinStock) {
			lineas.push(el('p', 'mt-1 text-red-700', `No alcanza: solo hay ${producto.stockActual} en stock.`));
		} else if (resultado !== null && resultado <= producto.stockMinimo) {
			lineas.push(el('p', 'mt-1 text-amber-800', `Quedará en stock bajo (mínimo ${producto.stockMinimo}).`));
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
		const nota = motivo.value.trim();
		try {
			const movimiento = await api('/api/inventario/movimientos', {
				method: 'POST',
				body: {
					productoId: producto.id,
					tipoMovimiento: tipo,
					cantidad: Number.parseInt(cantidad.value, 10),
					// A manual exit always says so in the history, to tell it from a sale.
					motivo: esAjuste ? [AJUSTE, nota].filter(Boolean).join(': ') : nota || null,
				},
			});
			dialogo.close();
			avisar(`${esAjuste ? 'Salida registrada' : 'Stock recibido'}: ${movimiento.producto}. Stock: ${movimiento.stockResultante}.`);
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
 * Used by "Nueva venta" (vender.js).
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
	return { nodo, prepararVenta, elegir };
}
