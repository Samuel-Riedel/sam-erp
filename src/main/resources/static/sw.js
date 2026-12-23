/*
 * SAM service worker: makes the app installable and lets the screen open without internet.
 *
 * What it caches: ONLY the app's own files (HTML, CSS, JS, icons). Never /api/: stock,
 * customers and the kardex must always come live from the server, and an old copy of
 * stock could lead to selling what is no longer there.
 *
 * Strategy "network first": with internet every file comes fresh from the server (so a
 * new version is used at once after a deploy) and the copy in the cache is refreshed;
 * without internet the saved copy is used. The app then shows its own "No hay conexión"
 * message on each data request.
 *
 * Changing VERSION (and the file list) cleans the old cache on the next visit.
 */
const VERSION = 'sam-v28';

const ARCHIVOS = [
	'/',
	'/index.html',
	'/manifest.json',
	'/css/app.css',
	'/js/app.js',
	'/js/api.js',
	'/js/dom.js',
	'/js/tema.js',
	'/js/honduras.js',
	'/js/inicio.js',
	'/js/inventario.js',
	'/js/pedido.js',
	'/js/vender.js',
	'/js/mas.js',
	'/js/kardex.js',
	'/js/clientes.js',
	'/js/historial-cliente.js',
	'/js/resumen.js',
	'/js/cliente-nuevo.js',
	'/js/categorias.js',
	'/js/fotos.js',
	'/js/cuenta.js',
	'/js/usuarios.js',
	'/js/telefono.js',
	'/img/icono.svg',
	'/img/venta-lista.jpg',
	'/img/icono-192.png',
	'/img/icono-512.png',
	'/img/apple-touch-icon.png',
];

self.addEventListener('install', (evento) => {
	evento.waitUntil(
		caches.open(VERSION)
			.then((cache) => cache.addAll(ARCHIVOS))
			// Network first means the new worker never serves stale files: it can take over at once.
			.then(() => self.skipWaiting()),
	);
});

self.addEventListener('activate', (evento) => {
	evento.waitUntil(
		caches.keys()
			.then((nombres) => Promise.all(nombres.filter((n) => n !== VERSION).map((n) => caches.delete(n))))
			.then(() => self.clients.claim()),
	);
});

self.addEventListener('fetch', (evento) => {
	const peticion = evento.request;
	const url = new URL(peticion.url);

	// Only the app's own files: not the API, not other sites, not POST/PUT/PATCH.
	if (peticion.method !== 'GET' || url.origin !== self.location.origin || url.pathname.startsWith('/api/')) {
		return;
	}
	evento.respondWith(redPrimero(peticion));
});

async function redPrimero(peticion) {
	const cache = await caches.open(VERSION);
	try {
		const respuesta = await fetch(peticion);
		if (respuesta.ok) {
			cache.put(peticion, respuesta.clone());
		}
		return respuesta;
	} catch (sinRed) {
		const guardada = await cache.match(peticion, { ignoreSearch: true });
		if (guardada) {
			return guardada;
		}
		// Opening the app ("/", "/#/inventario"...) without internet: serve the saved screen.
		if (peticion.mode === 'navigate') {
			const pantalla = await cache.match('/index.html');
			if (pantalla) {
				return pantalla;
			}
		}
		throw sinRed;
	}
}
