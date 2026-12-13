/**
 * Dates and times always in official Honduras time (business rule 1),
 * whatever the time zone of the phone or PC showing them.
 */

export const ZONA_HONDURAS = 'America/Tegucigalpa';

const formatoFechaLarga = new Intl.DateTimeFormat('es-HN', {
	timeZone: ZONA_HONDURAS, weekday: 'long', day: 'numeric', month: 'long', year: 'numeric',
});

const formatoHora = new Intl.DateTimeFormat('es-HN', {
	timeZone: ZONA_HONDURAS, hour: 'numeric', minute: '2-digit', hour12: true,
});

const formatoFechaHora = new Intl.DateTimeFormat('es-HN', {
	timeZone: ZONA_HONDURAS, day: '2-digit', month: '2-digit', year: 'numeric',
	hour: 'numeric', minute: '2-digit', hour12: true,
});

/** "sábado, 13 de diciembre de 2026" */
export function fechaLarga(fecha = new Date()) {
	const texto = formatoFechaLarga.format(fecha);
	return texto.charAt(0).toUpperCase() + texto.slice(1);
}

/** "12:45 p. m." */
export function hora(fecha = new Date()) {
	return formatoHora.format(fecha);
}

/** "13/12/2026, 12:45 p. m.", for timestamps from the API (e.g. "2026-12-13T12:45:00-06:00"). */
export function fechaHora(valor) {
	return formatoFechaHora.format(new Date(valor));
}

/**
 * "29/11/2026" for a calendar date from the API ("2026-11-29"). Read straight
 * from the text: a date has no time zone, so it must not go through Date.
 */
export function fechaCorta(fechaIso) {
	const [anio, mes, dia] = String(fechaIso).split('-');
	return `${dia}/${mes}/${anio}`;
}

/**
 * Keeps every element with data-hn-fecha / data-hn-hora showing the current
 * Honduras date and time, updated every few seconds.
 */
export function iniciarReloj() {
	const pintar = () => {
		const ahora = new Date();
		document.querySelectorAll('[data-hn-fecha]').forEach((el) => { el.textContent = fechaLarga(ahora); });
		document.querySelectorAll('[data-hn-hora]').forEach((el) => { el.textContent = hora(ahora); });
	};
	pintar();
	setInterval(pintar, 10_000);
}
