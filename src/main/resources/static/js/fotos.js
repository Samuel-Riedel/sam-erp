/**
 * Product photos: the thumbnail shown in lists, and the reduction of a photo
 * taken with the phone before sending it (a few tens of KB instead of several MB).
 */

import { api } from './api.js';
import { el } from './dom.js';

const LADO_MAXIMO = 600;
const cargadas = new Map(); // "id:version" -> promise of the data URL

/** One soft colour per category for products without a photo (full class names, so Tailwind finds them). */
const TONOS = [
	'bg-sky-100 text-sky-800 dark:bg-sky-950 dark:text-sky-300',
	'bg-emerald-100 text-emerald-800 dark:bg-emerald-950 dark:text-emerald-300',
	'bg-orange-100 text-orange-800 dark:bg-orange-950 dark:text-orange-300',
	'bg-purple-100 text-purple-800 dark:bg-purple-950 dark:text-purple-300',
	'bg-amber-100 text-amber-800 dark:bg-amber-950 dark:text-amber-300',
	'bg-rose-100 text-rose-800 dark:bg-rose-950 dark:text-rose-300',
];

/** Same category, same colour; without a category, the name decides. */
function tono(p) {
	const numero = p.categoriaId
		?? [...String(p.nombre ?? '')].reduce((suma, letra) => suma + letra.codePointAt(0), 0);
	return TONOS[numero % TONOS.length];
}

/**
 * Own drawings for products without a photo, chosen by words in the name or presentation.
 * The first match wins; a bottle is the default. Paths are drawn on a 48 x 48 grid.
 */
const DIBUJOS = [
	[/escoba|trapeador|mopa|cepillo|recogedor|escobill/, // broom
		'M24 5v22 M17 27h14l3 8H14z M17 35l-2 8 M24 35v8 M31 35l2 8'],
	[/esponja|fibra|guante|pano|trapo|toalla|franela/, // sponge
		'M9 20h30a3 3 0 0 1 3 3v12a3 3 0 0 1-3 3H9a3 3 0 0 1-3-3V23a3 3 0 0 1 3-3z M6 29h36 M14 25h.1 M24 23h.1 M33 25h.1 M19 34h.1 M30 34h.1'],
	[/spray|atomizador|aerosol|aromatizante|ambientador|vidrio/, // spray bottle
		'M18 20h12l3 6v14a3 3 0 0 1-3 3H18a3 3 0 0 1-3-3V26z M20 20v-6h8v6 M20 14v-5h12v5h-4 M36 8h5 M36 13l5 2 M19 31h10'],
	[/polvo|bolsa|saco|detergente en/, // bag
		'M15 8h18l-3 7c7 5 10 11 10 19 0 6-4 9-9 9H17c-5 0-9-3-9-9 0-8 3-14 10-19z M18 15h12 M18 31h12'],
	[/barra|pastilla/, // soap bar
		'M10 26h28a4 4 0 0 1 4 4v6a4 4 0 0 1-4 4H10a4 4 0 0 1-4-4v-6a4 4 0 0 1 4-4z M15 33h18 M16 18a4 4 0 1 0 0-.1 M29 13a6 6 0 1 0 0-.1'],
	[/galon|litro|\blts?\b|bidon|caneca|garrafa/, // gallon jug
		'M12 15h14l3-4h5l2 6v23a3 3 0 0 1-3 3H12a3 3 0 0 1-3-3V18a3 3 0 0 1 3-3z M15 15V9h8v6 M29 17h-6v6h13 M15 29h18v8H15z'],
];
// bottle
const BOTELLA = 'M20 5h8v7h-8z M19 12h10c0 4 6 6 6 13v15a3 3 0 0 1-3 3H16a3 3 0 0 1-3-3V25c0-7 6-9 6-13z M13 28h22v9H13';

/** Which drawing fits the product (lower case and without accents, so "Galón" matches "galon"). */
function dibujoDe(p) {
	const texto = `${p.nombre ?? ''} ${p.presentacion ?? ''}`
		.normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase();
	return DIBUJOS.find(([palabras]) => palabras.test(texto))?.[1] ?? BOTELLA;
}

const SVG = 'http://www.w3.org/2000/svg';

function dibujo(p) {
	const svg = document.createElementNS(SVG, 'svg');
	for (const [nombre, valor] of Object.entries({
		class: 'h-3/5 w-3/5', viewBox: '0 0 48 48', fill: 'none', stroke: 'currentColor',
		'stroke-width': '2.5', 'stroke-linecap': 'round', 'stroke-linejoin': 'round',
	})) {
		svg.setAttribute(nombre, valor);
	}
	const trazo = document.createElementNS(SVG, 'path');
	trazo.setAttribute('d', dibujoDe(p));
	svg.append(trazo);
	return svg;
}

/** Small square photo of a product; without one, a box with a drawing so lists stay aligned. */
export function miniatura(p) {
	return foto(p, 'h-14 w-14 shrink-0');
}

/** The same at any size: {@code tamano} are the box classes. */
export function foto(p, tamano) {
	if (!p.imagenVersion) {
		return el('span', {
			class: `flex items-center justify-center rounded-xl ${tono(p)} ${tamano}`,
			'aria-hidden': 'true',
		}, dibujo(p));
	}
	const imagen = el('img', { alt: '', class: `block rounded-xl bg-acento-suave object-cover ${tamano}` });
	const clave = `${p.id}:${p.imagenVersion}`;
	if (!cargadas.has(clave)) {
		cargadas.set(clave, api(`/api/productos/${encodeURIComponent(p.id)}/imagen`).then((r) => r.datos));
	}
	cargadas.get(clave).then((datos) => { imagen.src = datos; }).catch(() => cargadas.delete(clave));
	return imagen;
}

/** Reduces a picture file to a JPEG data URL of at most 600 px per side. */
export async function reducirFoto(archivo) {
	let original;
	try {
		original = await createImageBitmap(archivo);
	} catch {
		throw new Error('No se pudo leer esa imagen. Pruebe con otra foto (JPG o PNG).');
	}
	const escala = Math.min(1, LADO_MAXIMO / Math.max(original.width, original.height));
	const lienzo = el('canvas');
	lienzo.width = Math.round(original.width * escala);
	lienzo.height = Math.round(original.height * escala);
	const dibujo = lienzo.getContext('2d');
	dibujo.fillStyle = '#fff'; // transparent PNGs would turn black as JPEG
	dibujo.fillRect(0, 0, lienzo.width, lienzo.height);
	dibujo.drawImage(original, 0, 0, lienzo.width, lienzo.height);
	original.close();
	return lienzo.toDataURL('image/jpeg', 0.75);
}
