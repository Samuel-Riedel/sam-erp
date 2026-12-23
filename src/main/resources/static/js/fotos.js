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

/** Small square photo of a product; without one, a box with its initials so lists stay aligned. */
export function miniatura(p) {
	return foto(p, 'h-14 w-14 shrink-0', 'text-base');
}

/** The same at any size: {@code tamano} are the box classes, {@code letra} the size of the initials. */
export function foto(p, tamano, letra) {
	if (!p.imagenVersion) {
		return el('span', {
			class: `flex items-center justify-center rounded-xl bg-marca-50 font-bold text-marca-700 ${letra} ${tamano}`,
			'aria-hidden': 'true',
		}, iniciales(p.nombre));
	}
	const imagen = el('img', { alt: '', class: `block rounded-xl bg-marca-50 object-cover ${tamano}` });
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
