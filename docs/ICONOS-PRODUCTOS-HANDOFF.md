# Iconos Placeholder de Productos — Especificación Exacta (Entrega 6)

> **Propósito:** Definir los **10 dibujos SVG duotono** exactos y verificados que reemplazan los placeholders actuales de `src/main/resources/static/js/fotos.js`.
> **Por qué existía el error visual anterior:** En `fotos.js` se asignó `fill: 'var(--s-superficie)'` como **atributo XML** del `<path>`. Los atributos XML de SVG no resuelven variables CSS de forma fiable y caían a `#000000` (negro sólido), pintando una mancha negra en la etiqueta y en el hueco del asa; además los fondos saturados de `TONOS` competían con las etiquetas de `Agotado` / `Stock bajo`.
> **Solución:** Usar **clases CSS** en `src/main/frontend/app.css` (100 % compatible con la CSP, cero atributos `style` inline y cero `innerHTML`) + caja neutra limpia (`--prod-caja`) + contorno pizarra nítido (`--prod-trazo`) + relleno duotono suave por categoría (`--prod-tinte`) + etiqueta blanca limpia (`--prod-etiqueta`) y hueco del asa perforado al fondo de la caja (`--prod-caja`).

---

## 1. Reglas CSS para `src/main/frontend/app.css`

Agregar estos tokens a `:root` y `:root[data-modo="oscuro"]` en `src/main/frontend/app.css`:

```css
/* Dentro de :root (modo claro) */
--prod-caja: #f8fafc;
--prod-trazo: #334155;
--prod-etiqueta: #ffffff;
--prod-brillo: rgba(255, 255, 255, 0.85);
--prod-linea-op: 0.35;
--prod-relleno-mix: 34%;
--prod-relleno-base: #ffffff;

/* Dentro de :root[data-modo="oscuro"] */
--prod-caja: #1e2633;
--prod-trazo: #cbd5e1;
--prod-etiqueta: #161c26;
--prod-brillo: rgba(255, 255, 255, 0.22);
--prod-linea-op: 0.4;
--prod-relleno-mix: 28%;
--prod-relleno-base: #1e2633;
```

Y agregar las clases de capas SVG dentro de `@layer components` en `src/main/frontend/app.css`:

```css
/* 6 tintes suaves para el relleno interior del envase (uno por categoría) */
.tinte-sky { --prod-tinte: #38bdf8; }
.tinte-emerald { --prod-tinte: #34d399; }
.tinte-teal { --prod-tinte: #2dd4bf; }
.tinte-violet { --prod-tinte: #a78bfa; }
.tinte-amber { --prod-tinte: #fbbf24; }
.tinte-rose { --prod-tinte: #fb7185; }

/* Caja y capas del dibujo placeholder de productos (viewBox 64x64) */
.prod-icono-caja {
  background-color: var(--prod-caja);
  box-shadow: inset 0 0 0 1px var(--s-borde);
}
.prod-icono-svg {
  stroke: var(--prod-trazo);
  stroke-linecap: round;
  stroke-linejoin: round;
  fill: none;
}
.prod-relleno {
  fill: color-mix(in srgb, var(--prod-tinte, #38bdf8) var(--prod-relleno-mix), var(--prod-relleno-base));
  stroke: var(--prod-trazo);
  stroke-width: 2.2;
}
.prod-tapa {
  fill: color-mix(in srgb, var(--prod-tinte, #38bdf8) 18%, var(--prod-etiqueta));
  stroke: var(--prod-trazo);
  stroke-width: 2;
}
.prod-etiqueta {
  fill: var(--prod-etiqueta);
  stroke: var(--prod-trazo);
  stroke-width: 1.6;
}
.prod-hueco {
  fill: var(--prod-caja);
  stroke: var(--prod-trazo);
  stroke-width: 2;
}
.prod-trazo {
  fill: none;
  stroke: var(--prod-trazo);
  stroke-width: 2;
}
.prod-linea {
  fill: none;
  stroke: var(--prod-trazo);
  stroke-width: 1.7;
  stroke-opacity: var(--prod-linea-op);
}
.prod-brillo {
  fill: none;
  stroke: var(--prod-brillo);
  stroke-width: 2.2;
}
.prod-punto {
  fill: var(--prod-trazo);
  fill-opacity: 0.35;
  stroke: none;
}
.prod-burbuja {
  fill: color-mix(in srgb, var(--prod-tinte, #38bdf8) 28%, var(--prod-etiqueta));
  stroke: var(--prod-trazo);
  stroke-width: 1.6;
}
```

> **Nota opcional:** Si Samuel prefiere el tinte azul uniforme del mockup en todos los envases en lugar de variar el tinte suave por categoría, basta con usar siempre `tinte-sky` (una sola línea en `fotos.js`).

---

## 2. Los 10 diseños SVG exactos para `src/main/resources/static/js/fotos.js`

Copiar **literalmente** estas coordenadas (`viewBox="0 0 64 64"`) y renderizarlas con `document.createElementNS('http://www.w3.org/2000/svg', tag)` (cero `innerHTML`, cero atributos `style` inline):

```js
const TINTES = [
	'tinte-sky',
	'tinte-emerald',
	'tinte-teal',
	'tinte-violet',
	'tinte-amber',
	'tinte-rose',
];

function tinte(p) {
	const numero = p.categoriaId
		?? [...String(p.nombre ?? '')].reduce((suma, letra) => suma + letra.codePointAt(0), 0);
	return TINTES[numero % TINTES.length];
}

/**
 * 10 diseños duotono (viewBox 64x64). Cada elemento es [tag, atributos].
 * Las clases prod-* definen colores/rellenos en app.css (sin fill="var(...)" en XML).
 */
const FORMAS = {
	dispensador: [
		['path', { class: 'prod-tapa', d: 'M27.5 12.5V10.5A1.5 1.5 0 0 1 29 9h7.5A1.5 1.5 0 0 1 38 10.5v2H27.5z' }],
		['path', { class: 'prod-trazo', d: 'M38 10.5h3c1.5 0 2.7 1.1 3 2.7 M32 12.5V18' }],
		['path', { class: 'prod-tapa', d: 'M26.5 23v-3.5a1.5 1.5 0 0 1 1.5-1.5h8a1.5 1.5 0 0 1 1.5 1.5V23z' }],
		['path', { class: 'prod-relleno', d: 'M26.5 23h11c5 1.2 8.5 4.8 8.5 9.5V51a5 5 0 0 1-5 5H23a5 5 0 0 1-5-5V32.5c0-4.7 3.5-8.3 8.5-9.5z' }],
		['path', { class: 'prod-brillo', d: 'M22 32c0-2.6 1.4-4.7 3.5-5.7' }],
		['rect', { class: 'prod-etiqueta', x: '22.5', y: '34', width: '19', height: '14', rx: '3' }],
		['path', { class: 'prod-linea', d: 'M27 39.5h10 M29 43.5h6' }],
	],
	galon: [
		['path', { class: 'prod-tapa', d: 'M23 14v-4a2 2 0 0 1 2-2h6a2 2 0 0 1 2 2v4z' }],
		['path', { class: 'prod-linea', d: 'M23.5 11.2h9' }],
		['path', { class: 'prod-relleno', d: 'M23 14h10c3.2 1.2 8.8 1.5 12.2 4.3C47.8 20.4 49 23.4 49 27v24a5 5 0 0 1-5 5H20a5 5 0 0 1-5-5V24c0-3.8 2-6.5 4.8-8.1L23 14z' }],
		['path', { class: 'prod-hueco', d: 'M36.5 21.4a2 2 0 0 1 2.4-1.9c2.9.6 4.6 2.6 4.6 5.5v2a2 2 0 0 1-2 2h-3a2 2 0 0 1-2-2v-5.6z' }],
		['path', { class: 'prod-brillo', d: 'M19 25v8.5' }],
		['rect', { class: 'prod-etiqueta', x: '20.5', y: '34.5', width: '23', height: '14.5', rx: '3' }],
		['path', { class: 'prod-linea', d: 'M25.5 40h13 M28 44h8' }],
	],
	suavizante: [
		['path', { class: 'prod-tapa', d: 'M22 15.5V11a3.5 3.5 0 0 1 3.5-3.5h4A3.5 3.5 0 0 1 33 11v4.5z' }],
		['path', { class: 'prod-trazo', d: 'M21 15.5h13' }],
		['path', { class: 'prod-relleno', d: 'M22 15.5h11c5 1 10.8 3.6 13.8 9 2.4 4.4 2.4 11.2 1.2 19-.8 4.8-1.2 7.8-2.6 9.8-1.2 1.7-3.2 2.7-5.4 2.7H21c-3.8 0-6.5-2.6-6.8-6.4-.5-6.2-.2-14.2 1-21.1 1-6 3.5-10 6.8-13z' }],
		['path', { class: 'prod-hueco', d: 'M37.5 21.8c2.8.8 5 3.2 5.3 6.5.1 1.4-.1 2.7-.5 3.7-.5 1.2-2.1 1.5-3 .7-.9-.8-1.3-2-1.3-3.4 0-1.9-.6-3.4-1.7-4.6-.9-1-.1-3.2 1.2-2.9z' }],
		['path', { class: 'prod-brillo', d: 'M19 25.5c-.6 3-.9 6.2-1 9.5' }],
		['rect', { class: 'prod-etiqueta', x: '19.5', y: '36.5', width: '21', height: '13', rx: '6.5' }],
		['path', { class: 'prod-linea', d: 'M24.8 43c1.7-1.6 3.4-1.6 5.2 0s3.5 1.6 5.2 0' }],
	],
	atomizador: [
		['path', { class: 'prod-tapa', d: 'M25 14.5V12a3.5 3.5 0 0 1 3.5-3.5h10A3.5 3.5 0 0 1 42 12v3h-6l-2 3h-7l-2-3.5z' }],
		['path', { class: 'prod-tapa', d: 'M42 10h2.2a1.5 1.5 0 0 1 1.5 1.5V13a1.5 1.5 0 0 1-1.5 1.5H42z' }],
		['path', { class: 'prod-trazo', d: 'M37.5 15c.5 3 2 5.2 4.2 6.5 M26 22v-4h8v4' }],
		['path', { class: 'prod-linea', d: 'M49 9.5l3-1 M49.5 12.2h3 M49 15l3 1' }],
		['path', { class: 'prod-relleno', d: 'M26 22h8c1 5.5 9 9.5 9 17.5V51a5 5 0 0 1-5 5H22a5 5 0 0 1-5-5V39.5c0-8 8-12 9-17.5z' }],
		['path', { class: 'prod-brillo', d: 'M22 36c.6-2.8 2-5.2 3.6-7.2' }],
		['rect', { class: 'prod-etiqueta', x: '21.5', y: '38.5', width: '17', height: '11.5', rx: '2.5' }],
		['path', { class: 'prod-linea', d: 'M25.5 43h9 M27 46.5h6' }],
	],
	lavaplatos: [
		['path', { class: 'prod-tapa', d: 'M29.5 11V8.5A1.5 1.5 0 0 1 31 7h2a1.5 1.5 0 0 1 1.5 1.5V11z' }],
		['path', { class: 'prod-tapa', d: 'M27 16l1.5-5h7l1.5 5z' }],
		['path', { class: 'prod-relleno', d: 'M27 16h10c4.2 1.8 7 5 7 9.2 0 3.2-2.2 5.6-2.2 8.8s2.7 6 2.7 10.5V51a5 5 0 0 1-5 5H24.5a5 5 0 0 1-5-5v-6.5c0-4.5 2.7-7.3 2.7-10.5S20 28.4 20 25.2c0-4.2 2.8-7.4 7-9.2z' }],
		['path', { class: 'prod-brillo', d: 'M24 25.5c0-2 1-3.8 2.5-5' }],
		['rect', { class: 'prod-etiqueta', x: '24', y: '36.5', width: '16', height: '13', rx: '3' }],
		['path', { class: 'prod-linea', d: 'M32 39.8c1.7 1.9 2.4 3 2.4 4.1a2.4 2.4 0 0 1-4.8 0c0-1.1.7-2.2 2.4-4.1z' }],
		['circle', { class: 'prod-burbuja', cx: '46.5', cy: '14', r: '2.2' }],
		['circle', { class: 'prod-burbuja', cx: '50', cy: '19.5', r: '1.4' }],
	],
	botella: [
		['path', { class: 'prod-tapa', d: 'M27.5 14V9.5a2 2 0 0 1 2-2h5a2 2 0 0 1 2 2V14z' }],
		['path', { class: 'prod-linea', d: 'M28 11.2h8' }],
		['path', { class: 'prod-relleno', d: 'M27.5 14h9v3c0 2.8 8.5 5.5 8.5 12.5V51a5 5 0 0 1-5 5H24a5 5 0 0 1-5-5V29.5c0-7 8.5-9.7 8.5-12.5z' }],
		['path', { class: 'prod-brillo', d: 'M23 28.5c0-2.8 1.5-5 3.6-6.8' }],
		['rect', { class: 'prod-etiqueta', x: '23', y: '32', width: '18', height: '16', rx: '3' }],
		['path', { class: 'prod-linea', d: 'M27 38h10 M29 42.5h6' }],
	],
	bolsa: [
		['path', { class: 'prod-tapa', d: 'M19 10h26a2 2 0 0 1 2 2v4H17v-4a2 2 0 0 1 2-2z' }],
		['path', { class: 'prod-relleno', d: 'M17 16h30l2 33a7 7 0 0 1-7 7H22a7 7 0 0 1-7-7z' }],
		['path', { class: 'prod-linea', d: 'M17.5 21h29' }],
		['circle', { class: 'prod-etiqueta', cx: '32', cy: '37', r: '9.5' }],
		['path', { class: 'prod-linea', d: 'M32 32.3c2.4 2.7 3.5 4.4 3.5 6a3.5 3.5 0 0 1-7 0c0-1.6 1.1-3.3 3.5-6z' }],
	],
	escoba: [
		['path', { class: 'prod-tapa', d: 'M30 30V10a2 2 0 0 1 4 0v20z' }],
		['path', { class: 'prod-etiqueta', d: 'M23 30h18a3 3 0 0 1 3 3v4H20v-4a3 3 0 0 1 3-3z' }],
		['path', { class: 'prod-relleno', d: 'M20 37h24l4.5 16.2a2.2 2.2 0 0 1-2.1 2.8H17.6a2.2 2.2 0 0 1-2.1-2.8z' }],
		['path', { class: 'prod-linea', d: 'M26 44l-1.5 12 M32 44v12 M38 44l1.5 12' }],
	],
	esponja: [
		['path', { class: 'prod-etiqueta', d: 'M12 29v-3a5 5 0 0 1 5-5h30a5 5 0 0 1 5 5v3z' }],
		['path', { class: 'prod-relleno', d: 'M12 29h40v14a6 6 0 0 1-6 6H18a6 6 0 0 1-6-6z' }],
		['circle', { class: 'prod-punto', cx: '21', cy: '37', r: '1.6' }],
		['circle', { class: 'prod-punto', cx: '30', cy: '42', r: '1.6' }],
		['circle', { class: 'prod-punto', cx: '39', cy: '36', r: '1.6' }],
		['circle', { class: 'prod-punto', cx: '44', cy: '42.5', r: '1.3' }],
		['circle', { class: 'prod-burbuja', cx: '20', cy: '14', r: '3' }],
		['circle', { class: 'prod-burbuja', cx: '29', cy: '10.5', r: '2' }],
		['circle', { class: 'prod-burbuja', cx: '45', cy: '13.5', r: '1.8' }],
	],
	barra: [
		['path', { class: 'prod-relleno', d: 'M11 35c0-6.5 9.4-11 21-11s21 4.5 21 11v5c0 6.5-9.4 11-21 11s-21-4.5-21-11z' }],
		['ellipse', { class: 'prod-etiqueta', cx: '32', cy: '34.5', rx: '14.5', ry: '5.8' }],
		['circle', { class: 'prod-burbuja', cx: '19', cy: '16', r: '3' }],
		['circle', { class: 'prod-burbuja', cx: '32', cy: '11.5', r: '4.2' }],
		['circle', { class: 'prod-burbuja', cx: '45', cy: '17.5', r: '2' }],
	],
};

/** Mapeo optimizado para el catálogo real de SAM (el primero que coincide gana). */
const DIBUJOS = [
	[/escoba|trapeador|mopa|cepillo|recogedor|escobill/, 'escoba'],
	[/esponja|fibra|guante|pano|trapo|toalla|franela/, 'esponja'],
	[/polvo|bolsa|saco/, 'bolsa'],
	[/barra|pastilla/, 'barra'],
	[/plato|loza|lavaplatos|vajilla/, 'lavaplatos'],
	[/spray|atomizador|aerosol|ambientador|vidrio|desengrasante|brillo|llanta|silicona|armor/, 'atomizador'],
	[/cloro|lavandina|galon|bidon|caneca|garrafa/, 'galon'],
	[/suavizante|jabon de ropa|detergente/, 'suavizante'],
	[/jabon.*mano|crema|dispensador|gel|jabon liquido/, 'dispensador'],
	[/desinfectante|piso|pino|shampoo|champu|limpiador|alfombra/, 'botella'],
];
```

Y el renderizado limpio en `fotos.js`:

```js
function dibujo(p) {
	const svg = svgEl('svg', {
		class: 'prod-icono-svg h-4/5 w-4/5',
		viewBox: '0 0 64 64',
	});
	for (const [etiqueta, atributos] of dibujoDe(p)) {
		svg.append(svgEl(etiqueta, atributos));
	}
	return svg;
}

export function foto(p, tamano) {
	if (!p.imagenVersion) {
		return el('span', {
			class: `prod-icono-caja flex items-center justify-center rounded-xl ${tinte(p)} ${tamano}`,
			'aria-hidden': 'true',
		}, dibujo(p));
	}
	...
}
```
