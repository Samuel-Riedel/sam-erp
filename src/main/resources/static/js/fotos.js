/**
 * Product photos: the thumbnail shown in lists, and the reduction of a photo
 * taken with the phone before sending it (a few tens of KB instead of several MB).
 */

import { api } from './api.js';
import { el } from './dom.js';

const LADO_MAXIMO = 600;
const cargadas = new Map(); // "id:version" -> promise of the data URL

/** "Jabón Líquido" -> "JL": what a product without a photo shows. */
export function iniciales(nombre) {
	return String(nombre ?? '').split(/\s+/)
		.map((palabra) => palabra.match(/[\p{L}\p{N}]/u)?.[0] ?? '')
		.join('').slice(0, 2).toUpperCase();
}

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

/** Small square photo of a product; without one, a box with its initials so lists stay aligned. */
export function miniatura(p) {
	return foto(p, 'h-14 w-14 shrink-0', 'text-base');
}

/** The same at any size: {@code tamano} are the box classes, {@code letra} the size of the initials. */
export function foto(p, tamano, letra) {
	if (!p.imagenVersion) {
		return el('span', {
			class: `flex items-center justify-center rounded-xl font-bold ${tono(p)} ${letra} ${tamano}`,
			'aria-hidden': 'true',
		}, iniciales(p.nombre));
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
