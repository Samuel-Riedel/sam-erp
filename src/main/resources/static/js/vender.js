/**
 * "Nueva venta" (#/vender), a point of sale (docs/UX-DISENO-SAM.md, section 4).
 *
 * Phones and tablets: 1) catalogue, tap a product to add one unit; 2) confirm
 * (basket, optional customer and note). From 1024px both are side by side.
 * Everything is saved in ONE transaction (POST /api/inventario/pedidos): if a
 * product has not enough stock, nothing is saved and the basket stays.
 *
 * #/vender?cliente=5&producto=3&cantidad=2 opens it already filled in.
 */

import { api } from './api.js';
import { pastillasCategorias } from './categorias.js';
import { avisar, confirmar, el, notaPlegable, ponerCabecera, protegerSalida } from './dom.js';
import { foto, miniatura } from './fotos.js';
import { fechaCorta, hoyHonduras } from './honduras.js';
import { crearSelectorCliente } from './inventario.js';
import { filtrarProductos, leerCantidad, lineasDelPedido } from './pedido.js';
import { PESTANA_WHATSAPP, enlaceWhatsApp, numeroInternacional } from './telefono.js';

const MAXIMO_LINEAS = 100; // same limit as the server
const CLAVE_VISTA = 'sam.vender.vista';
const CAMPO = 'block w-full border border-borde bg-superficie text-base focus:border-acento focus:outline-none focus:ring-2 focus:ring-acento/30';
const BOTON = 'flex min-h-12 w-full items-center justify-center rounded-xl px-4 py-3 text-sm font-semibold';

const unidadesTexto = (n) => `${n} ${n === 1 ? 'ud' : 'uds'}`;

/**
 * @param {HTMLElement} contenedor
 * @param {URLSearchParams} parametros optional cliente, producto and cantidad
 */
export function pintarVender(contenedor, parametros) {
	/** @type {Map<number, number>} productoId → quantity, in the order they were chosen */
	const cantidades = new Map();
	/** @type {Map<number, object>} productoId → product as the server sent it */
	const productos = new Map();
	let cliente = null;
	let paso = 1;
	let guardando = false;
	let enviando = false;
	let cargado = false;
	let vista = localStorage.getItem(CLAVE_VISTA) === 'lista' ? 'lista' : 'cuadricula';
	/** Controls on screen, updated in place so typing a quantity never loses the focus. */
	const enCatalogo = new Map();
	const enCanasta = new Map();
	const pantallaAncha = window.matchMedia('(min-width: 1024px)');

	const buscador = el('input', {
		type: 'search', autocomplete: 'off', 'aria-label': 'Buscar producto', placeholder: 'Buscar producto...',
		class: `${CAMPO} h-11 min-w-0 flex-1 rounded-full px-4`,
	});
	const botonVista = el('button', {
		type: 'button',
		class: 'h-11 shrink-0 rounded-full bg-superficie px-4 text-sm font-medium text-acento ring-1 ring-borde hover:bg-superficie-alt',
	});
	const categoria = pastillasCategorias(() => pintarCatalogo());
	const catalogo = el('div', null, el('p', 'text-sm text-tenue', 'Cargando productos…'));
	const zonaCatalogo = el('section', { class: 'min-w-0 space-y-3', 'aria-label': 'Catálogo' },
		el('div', 'flex gap-2', buscador, botonVista),
		categoria.nodo,
		catalogo);

	const total = el('span', 'rounded-full bg-acento-suave px-2.5 py-1 text-xs font-semibold text-acento');
	const lineas = el('ul', 'divide-y divide-borde');
	const vacio = el('p', 'py-6 text-center text-sm text-tenue', 'Toca un producto ',
		el('span', 'hidden lg:inline', 'a la izquierda '), 'para empezar la venta.');
	const selector = crearSelectorCliente((c) => { cliente = c; actualizarTotales(); });
	const recompra = el('p', 'mt-2 text-xs text-tenue');
	const nota = el('input', {
		type: 'text', maxlength: 255, 'aria-label': 'Nota (opcional)', placeholder: 'Ej.: Venta',
		class: `${CAMPO} rounded-lg px-3 py-2 text-sm`,
	});
	const error = el('p', { class: 'rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700', role: 'alert', hidden: true });
	const confirmarVenta = el('button', { type: 'button', class: `${BOTON} bg-cta text-cta-texto hover:bg-cta-hover disabled:opacity-50` });
	const panel = el('section', {
		class: 'min-w-0 flex-col gap-3 lg:sticky lg:top-20 lg:flex lg:max-h-[calc(100dvh-6rem)] lg:rounded-2xl lg:bg-superficie lg:p-4 lg:shadow-sm lg:ring-1 lg:ring-borde',
		'aria-label': 'Canasta',
	},
	el('div', 'hidden items-center justify-between lg:flex',
		el('h2', 'text-lg font-semibold text-tinta', 'Canasta'), total),
	el('div', 'min-h-0 space-y-3 lg:flex-1 lg:overflow-y-auto lg:p-0.5',
		el('div', 'rounded-2xl bg-superficie px-4 py-1 shadow-sm ring-1 ring-borde lg:px-0 lg:shadow-none lg:ring-0', lineas, vacio),
		el('div', 'rounded-2xl bg-superficie p-4 shadow-sm ring-1 ring-borde lg:p-0 lg:shadow-none lg:ring-0',
			selector.nodo, recompra),
		notaPlegable(nota)),
	el('div', 'mt-3 space-y-2 lg:mt-0',
		error,
		confirmarVenta,
		el('p', 'text-center text-xs text-green-700', 'Listo para compartir por WhatsApp')));

	const textoBarra = el('span', null);
	const barra = el('button', {
		type: 'button',
		class: 'fixed inset-x-3 bottom-[calc(5rem+env(safe-area-inset-bottom))] z-10 flex min-h-12 items-center justify-between gap-3 rounded-full bg-barra px-5 text-sm font-semibold text-barra-texto shadow-lg dark:border dark:border-white/15 md:bottom-4 md:left-[15.75rem] lg:hidden',
	}, textoBarra, el('span', 'text-barra-acento', 'Continuar →'));

	const raiz = el('div', 'lg:grid lg:grid-cols-[minmax(0,1fr)_320px] lg:items-start lg:gap-4 xl:grid-cols-[minmax(0,1fr)_380px]',
		zonaCatalogo, panel, barra);
	contenedor.append(raiz);
	protegerSalida(() => raiz.isConnected && cantidades.size > 0);

	// --- quantities -------------------------------------------------------------

	const cantidadDe = (id) => cantidades.get(id) ?? 0;

	function fijar(id, pedida) {
		const p = productos.get(id);
		if (!p || guardando) {
			return;
		}
		const cantidad = Math.max(0, Math.min(pedida, p.stockActual));
		if (pedida > p.stockActual) {
			avisar(`Solo hay ${p.stockActual} de ${p.nombre}.`, 'error');
		}
		if (cantidad > 0 && !cantidades.has(id) && cantidades.size >= MAXIMO_LINEAS) {
			avisar(`Máximo ${MAXIMO_LINEAS} productos por venta.`, 'error');
			return;
		}
		if (cantidad > 0) {
			cantidades.set(id, cantidad);
		} else {
			cantidades.delete(id);
		}
		error.hidden = true;
		enCatalogo.get(id)?.();
		pintarCanasta();
	}

	/** "− [n] +"; tapping the number lets the exact quantity be typed. */
	function contador(p) {
		const boton = (signo, etiqueta) => el('button', {
			type: 'button', 'aria-label': `${etiqueta} una unidad de ${p.nombre}`,
			class: 'h-10 w-10 shrink-0 rounded-lg text-xl font-semibold text-acento hover:bg-acento-suave disabled:opacity-30',
		}, signo);
		const menos = boton('−', 'Quitar');
		const mas = boton('+', 'Añadir');
		const campo = el('input', {
			type: 'text', inputmode: 'numeric', 'aria-label': `Cantidad de ${p.nombre}`,
			class: 'h-10 w-full min-w-0 rounded-lg bg-transparent text-center text-base font-semibold focus:bg-superficie focus:outline-none focus:ring-2 focus:ring-acento/40',
		});
		const nodo = el('div', 'flex items-center rounded-lg ring-1 ring-borde', menos, campo, mas);
		const actualizar = () => {
			const n = cantidadDe(p.id);
			if (document.activeElement !== campo) {
				campo.value = String(n);
			}
			mas.disabled = n >= p.stockActual;
		};
		menos.addEventListener('click', () => fijar(p.id, cantidadDe(p.id) - 1));
		mas.addEventListener('click', () => fijar(p.id, cantidadDe(p.id) + 1));
		// Applied when leaving the field: an empty field while retyping must not remove the line.
		campo.addEventListener('change', () => fijar(p.id, leerCantidad(campo.value)));
		campo.addEventListener('blur', actualizar);
		campo.addEventListener('focus', () => campo.select());
		campo.addEventListener('keydown', (evento) => {
			if (evento.key === 'Enter') {
				campo.blur();
			}
		});
		return { nodo, actualizar };
	}

	// --- catalogue ---------------------------------------------------------------

	function tarjeta(p) {
		const enLista = vista === 'lista';
		const agotado = p.stockActual === 0;
		const aviso = agotado
			? el('span', 'rounded-full bg-red-50 px-2 py-0.5 text-xs font-medium text-red-700 ring-1 ring-red-200', 'Agotado')
			: p.stockBajo && el('span', 'rounded-full bg-amber-50 px-2 py-0.5 text-xs font-medium text-amber-800 ring-1 ring-amber-200', 'Poco');
		const sumar = el('button', {
			type: 'button', disabled: agotado,
			'aria-label': agotado ? `${p.nombre}, agotado` : `Añadir ${p.nombre}`,
			class: `w-full text-left disabled:cursor-not-allowed ${enLista ? 'flex min-w-0 items-center gap-3' : 'block'}`,
		},
		enLista ? miniatura(p) : foto(p, 'aspect-[4/3] w-full', 'text-2xl'),
		el('span', enLista ? 'block min-w-0 flex-1' : 'mt-2 block',
			el('span', 'block break-words text-sm font-semibold leading-snug text-tinta', p.nombre),
			el('span', 'mt-0.5 block text-xs text-tenue',
				[p.presentacion, `Stock ${p.stockActual}`].filter(Boolean).join(' · ')),
			aviso && el('span', 'mt-1 inline-block', aviso)));
		sumar.addEventListener('click', () => fijar(p.id, cantidadDe(p.id) + 1));

		const badge = el('span', 'pointer-events-none absolute right-2 top-2 flex h-7 min-w-7 items-center justify-center rounded-full bg-badge px-1.5 text-xs font-bold text-badge-texto shadow');
		const pasos = contador(p);
		const hueco = el('div', enLista ? 'w-32 shrink-0' : 'mt-2', pasos.nodo);
		const nodo = el('li', null, sumar, hueco, badge);

		const actualizar = () => {
			const n = cantidadDe(p.id);
			nodo.className = `relative rounded-2xl bg-superficie p-2 ${enLista ? 'flex items-center gap-2' : 'flex flex-col justify-between'} `
				+ (n > 0 ? 'ring-2 ring-elegido' : 'ring-1 ring-borde') + (agotado ? ' opacity-50' : '');
			badge.textContent = String(n);
			badge.hidden = n === 0 || enLista;
			hueco.hidden = n === 0;
			pasos.actualizar();
		};
		actualizar();
		return { nodo, actualizar };
	}

	function pintarCatalogo() {
		botonVista.textContent = vista === 'lista' ? 'Cuadrícula' : 'Lista';
		botonVista.setAttribute('aria-label', `Ver como ${botonVista.textContent.toLowerCase()}`);
		if (!cargado) {
			return;
		}
		enCatalogo.clear();
		// Sold-out products go last; alphabetical within each group.
		const visibles = filtrarProductos([...productos.values()], buscador.value).filter(categoria.coincide)
			.sort((a, b) => (a.stockActual === 0) - (b.stockActual === 0) || a.nombre.localeCompare(b.nombre, 'es'));
		if (visibles.length === 0) {
			catalogo.replaceChildren(el('p', 'rounded-2xl bg-superficie px-4 py-8 text-center text-sm text-tenue ring-1 ring-borde',
				productos.size === 0 ? 'Todavía no hay productos activos.' : 'Ningún producto coincide con la búsqueda.'));
			return;
		}
		catalogo.replaceChildren(el('ul', vista === 'lista' ? 'space-y-2' : 'grid grid-cols-2 gap-3 sm:grid-cols-3 2xl:grid-cols-4',
			...visibles.map((p) => {
				const t = tarjeta(p);
				enCatalogo.set(p.id, t.actualizar);
				return t.nodo;
			})));
	}

	// --- basket ------------------------------------------------------------------

	function filaCanasta(p) {
		const pasos = contador(p);
		const quitar = el('button', { type: 'button', class: 'text-xs font-medium text-red-700 hover:underline' }, 'Quitar');
		quitar.addEventListener('click', () => fijar(p.id, 0));
		const nodo = el('li', 'flex items-center gap-3 py-3',
			miniatura(p),
			el('div', 'min-w-0 flex-1',
				el('p', 'break-words text-sm font-semibold leading-snug text-tinta', p.nombre),
				p.presentacion && el('p', 'text-xs text-tenue', p.presentacion),
				quitar),
			el('div', 'w-32 shrink-0', pasos.nodo));
		return { nodo, actualizar: pasos.actualizar };
	}

	function pintarCanasta() {
		for (const [id, fila] of enCanasta) {
			if (!cantidades.has(id)) {
				fila.nodo.remove();
				enCanasta.delete(id);
			}
		}
		for (const id of cantidades.keys()) {
			if (!enCanasta.has(id)) {
				const fila = filaCanasta(productos.get(id));
				enCanasta.set(id, fila);
				lineas.append(fila.nodo);
			}
			enCanasta.get(id).actualizar();
		}
		actualizarTotales();
	}

	function actualizarTotales() {
		const unidades = lineasDelPedido(cantidades).reduce((suma, l) => suma + l.cantidad, 0);
		total.textContent = unidadesTexto(unidades);
		total.hidden = unidades === 0;
		vacio.hidden = unidades > 0;
		recompra.textContent = cliente ? `Próxima recompra en ${cliente.frecuenciaRecompraDias} días.` : '';
		confirmarVenta.textContent = enviando ? 'Guardando…'
			: `Confirmar venta${unidades > 0 ? ` (${unidadesTexto(unidades)})` : ''}`;
		confirmarVenta.disabled = guardando || unidades === 0;
		textoBarra.textContent = `Ver canasta · ${unidadesTexto(unidades)}`;
		barra.hidden = unidades === 0 || paso !== 1;
		// Room under the catalogue so the floating bar never covers the last products.
		for (const clase of ['pb-36', 'md:pb-24', 'lg:pb-0']) {
			zonaCatalogo.classList.toggle(clase, !barra.hidden);
		}
	}

	// --- steps (below 1024px) ----------------------------------------------------

	function mostrarPaso(nuevo) {
		paso = nuevo;
		zonaCatalogo.classList.toggle('hidden', paso !== 1);
		zonaCatalogo.classList.toggle('lg:block', paso !== 1);
		panel.classList.toggle('hidden', paso !== 2);
		panel.classList.toggle('flex', paso === 2);
		actualizarTotales();
		const confirmando = paso === 2 && !pantallaAncha.matches;
		ponerCabecera(confirmando ? 'Confirmar venta' : 'Nueva venta',
			confirmando ? () => history.back() : null, 'lg');
		window.scrollTo(0, 0);
	}

	// Step 2 is an entry of the history, so the phone's "back" returns to the catalogue.
	barra.addEventListener('click', () => {
		history.pushState({ ventaPaso: 2 }, '');
		mostrarPaso(2);
	});
	function alRetroceder() {
		if (!raiz.isConnected) {
			window.removeEventListener('popstate', alRetroceder);
		} else if (location.hash === '#/vender') {
			mostrarPaso(history.state?.ventaPaso === 2 ? 2 : 1);
		}
	}
	window.addEventListener('popstate', alRetroceder);
	function alCambiarAncho() {
		if (!raiz.isConnected) {
			pantallaAncha.removeEventListener('change', alCambiarAncho);
		} else {
			mostrarPaso(paso);
		}
	}
	pantallaAncha.addEventListener('change', alCambiarAncho);

	// --- save --------------------------------------------------------------------

	async function guardar() {
		if (confirmarVenta.disabled) {
			return;
		}
		const pedido = lineasDelPedido(cantidades);
		guardando = true;
		error.hidden = true;
		actualizarTotales();
		try {
			const venta = await selector.prepararVenta();
			if (!venta) {
				return; // the new customer card says what to fix
			}
			const quien = venta.clienteNuevo ?? cliente;
			const unidades = pedido.reduce((suma, l) => suma + l.cantidad, 0);
			const seguro = await confirmar('¿Confirmar esta venta?',
				`${pedido.length} ${pedido.length === 1 ? 'producto' : 'productos'}, ${unidades} ${unidades === 1 ? 'unidad' : 'unidades'}. `
					+ (quien ? `Cliente: ${quien.nombre}.` : 'Sin cliente anotado.'),
				'Sí, registrar venta');
			if (!seguro || !raiz.isConnected) {
				return;
			}
			enviando = true;
			actualizarTotales();
			await api('/api/inventario/pedidos', {
				method: 'POST',
				body: {
					tipoMovimiento: 'SALIDA',
					clienteId: cliente?.id ?? null,
					clienteNuevo: venta.clienteNuevo,
					motivo: nota.value.trim() || null,
					lineas: pedido,
				},
			});
			const vendido = {
				cliente: venta.clienteNuevo ?? cliente,
				lineas: pedido.map((l) => ({ ...productos.get(l.productoId), cantidad: l.cantidad })),
			};
			cantidades.clear();
			protegerSalida(null);
			pintarExito(vendido);
		} catch (e) {
			error.textContent = `${e.message} No se guardó nada: corrija y vuelva a intentarlo.`;
			error.hidden = false;
			// someone else may have sold meanwhile: show the stock as it is now
			guardando = false;
			enviando = false;
			await cargarProductos().catch(() => {});
		} finally {
			guardando = false;
			enviando = false;
			actualizarTotales();
		}
	}
	confirmarVenta.addEventListener('click', guardar);

	/** Starts again with an empty basket. */
	function reiniciar() {
		if (history.state?.ventaPaso === 2) {
			history.replaceState(null, '');
		}
		contenedor.replaceChildren();
		window.removeEventListener('popstate', alRetroceder);
		pantallaAncha.removeEventListener('change', alCambiarAncho);
		pintarVender(contenedor, new URLSearchParams());
	}

	function pintarExito(vendido) {
		const dialogo = dialogoExito(vendido, {
			nueva: () => { dialogo.close(); reiniciar(); },
			inicio: () => { dialogo.close(); location.hash = '#/inicio'; },
		});
		const cerrar = () => dialogo.close();
		window.addEventListener('hashchange', cerrar, { once: true });
		dialogo.addEventListener('cancel', (evento) => { // Esc key / Android back
			evento.preventDefault();
			dialogo.close();
			reiniciar();
		});
		dialogo.addEventListener('close', () => {
			window.removeEventListener('hashchange', cerrar);
			dialogo.remove();
		});
		document.body.append(dialogo);
		dialogo.showModal();
	}

	// --- loading -----------------------------------------------------------------

	/** (Re)loads stock from the server; the basket is kept, trimmed to what is left. */
	async function cargarProductos() {
		const lista = await api('/api/productos');
		productos.clear();
		for (const p of lista) {
			productos.set(p.id, p);
		}
		for (const [id, cantidad] of [...cantidades]) {
			const queda = Math.min(cantidad, productos.get(id)?.stockActual ?? 0);
			if (queda > 0) {
				cantidades.set(id, queda);
			} else {
				cantidades.delete(id);
			}
		}
		cargado = true;
		enCanasta.clear();
		lineas.replaceChildren();
		pintarCatalogo();
		pintarCanasta();
	}

	async function precargar() {
		const productoId = Number(parametros.get('producto'));
		const clienteId = Number(parametros.get('cliente'));
		if (productoId) {
			const p = productos.get(productoId);
			if (!p || p.stockActual === 0) {
				avisar(p ? `${p.nombre} está agotado.` : 'Ese producto ya no está disponible.', 'error');
			} else {
				fijar(productoId, leerCantidad(parametros.get('cantidad')) || 1);
			}
		}
		if (clienteId) {
			try {
				const encontrado = await api(`/api/clientes/${clienteId}`);
				if (raiz.isConnected && encontrado.activo) {
					selector.elegir(encontrado);
				}
			} catch (e) {
				avisar(e.message, 'error');
			}
		}
	}

	let espera = null;
	buscador.addEventListener('input', () => {
		clearTimeout(espera);
		espera = setTimeout(pintarCatalogo, 150);
	});
	botonVista.addEventListener('click', () => {
		vista = vista === 'lista' ? 'cuadricula' : 'lista';
		localStorage.setItem(CLAVE_VISTA, vista);
		pintarCatalogo();
	});

	pintarCatalogo();
	mostrarPaso(1);
	cargarProductos()
		.then(() => {
			// Used once: a reload or the "Vender" button must not fill the basket again.
			if (parametros.size > 0) {
				history.replaceState(null, '', '#/vender');
				window.dispatchEvent(new Event('sam:ruta'));
				return precargar();
			}
			return undefined;
		})
		.catch((e) => {
			catalogo.replaceChildren(el('p', { class: 'rounded-xl bg-red-50 px-4 py-3 text-sm text-red-700', role: 'alert' }, e.message));
		});
}

/** Text sent to the customer. */
function resumenWhatsApp({ cliente, lineas }) {
	return [
		`Hola${cliente ? ` ${cliente.nombre}` : ''}, gracias por su compra (${fechaCorta(hoyHonduras())}):`,
		...lineas.map((l) => `• ${l.cantidad} × ${l.nombre}${l.presentacion ? ` (${l.presentacion})` : ''}`),
	].join('\n');
}

function dialogoExito(vendido, { nueva, inicio }) {
	const mensaje = resumenWhatsApp(vendido);
	const numero = numeroInternacional(vendido.cliente?.telefono);

	const copiar = el('button', { type: 'button', class: `${BOTON} text-acento hover:bg-acento-suave` }, 'Copiar resumen');
	const texto = el('textarea', { class: `${CAMPO} rounded-lg p-2 text-sm`, rows: 5, readonly: true, hidden: true, 'aria-label': 'Resumen de la venta' });
	texto.value = mensaje;
	copiar.addEventListener('click', async () => {
		try {
			await navigator.clipboard.writeText(mensaje);
			avisar('Resumen copiado.');
		} catch {
			// No clipboard without HTTPS: show the text so it can be copied by hand.
			texto.hidden = false;
			texto.select();
		}
	});

	const otra = el('button', { type: 'button', class: `${BOTON} bg-cta text-cta-texto hover:bg-cta-hover` }, 'Nueva venta');
	const volver = el('button', { type: 'button', class: `${BOTON} text-tinta ring-1 ring-borde hover:bg-superficie-alt` }, 'Ir al Inicio');
	otra.addEventListener('click', nueva);
	volver.addEventListener('click', inicio);

	return el('dialog', {
		class: 'm-auto max-h-[calc(100dvh-2rem)] w-[calc(100%-2rem)] max-w-md overflow-y-auto rounded-2xl bg-superficie p-0 shadow-xl backdrop:bg-slate-900/50',
		'aria-label': 'Venta registrada',
	}, el('div', 'space-y-3 p-5',
		el('img', {
			src: '/img/venta-lista.jpg', alt: '', width: 144, height: 144,
			class: 'arte-exito mx-auto h-36 w-36 object-contain dark:rounded-3xl dark:bg-superficie dark:p-2',
		}),
		el('h2', 'text-center text-xl font-bold text-acento', '¡Venta registrada!'),
		vendido.cliente && el('p', 'text-center text-sm text-tenue', vendido.cliente.nombre),
		el('ul', 'divide-y divide-borde rounded-xl bg-superficie-alt px-3', ...vendido.lineas.map((l) =>
			el('li', 'flex justify-between gap-3 py-2 text-sm',
				el('span', 'min-w-0 text-tinta', l.nombre, l.presentacion ? ` · ${l.presentacion}` : ''),
				el('b', 'shrink-0', `× ${l.cantidad}`)))),
		el('a', {
			class: `${BOTON} bg-green-600 text-white hover:bg-green-700`,
			href: enlaceWhatsApp(numero ?? '', mensaje), target: PESTANA_WHATSAPP, rel: 'noopener noreferrer',
		}, 'Compartir por WhatsApp'),
		!numero && copiar,
		!numero && texto,
		otra,
		volver));
}
