/**
 * "Mi cuenta": change one's own password.
 *
 * The server closes every session opened before the change (lost phone,
 * shared device) and answers with a fresh token, so this one stays open.
 */
import { cambiarPassword } from './api.js';
import { avisar, el } from './dom.js';

const MINIMO = 8;
const MAXIMO = 72; // the most BCrypt can use, same as the server

const CLASE_CAMPO = 'mt-1 block w-full rounded-lg border border-slate-300 bg-white px-3 py-2.5 text-base focus:border-marca-600 focus:outline-none focus:ring-2 focus:ring-marca-600/30';

/**
 * Opens the "Cambiar contraseña" window.
 *
 * @param {(usuario: object) => void} alCambiar called with the account after a successful change
 */
export function abrirCambioPassword(alCambiar) {
	const campo = (id, etiqueta, autocomplete, ayuda) => {
		const control = el('input', {
			id, type: 'password', autocomplete, required: true, maxlength: 128, class: CLASE_CAMPO,
		});
		return {
			control,
			bloque: el('div', null,
				el('label', { for: id, class: 'block text-sm font-medium text-slate-700' }, etiqueta),
				control,
				ayuda && el('p', 'mt-1 text-xs text-slate-500', ayuda)),
		};
	};
	const actual = campo('pw-actual', 'Contraseña actual', 'current-password');
	const nueva = campo('pw-nueva', 'Contraseña nueva', 'new-password',
		`Entre ${MINIMO} y ${MAXIMO} caracteres. Mejor una frase fácil de recordar.`);
	const repetir = campo('pw-repetir', 'Repita la contraseña nueva', 'new-password');

	const mostrar = el('input', { id: 'pw-mostrar', type: 'checkbox', class: 'h-4 w-4 accent-marca-700' });
	mostrar.addEventListener('change', () => {
		for (const c of [actual, nueva, repetir]) {
			c.control.type = mostrar.checked ? 'text' : 'password';
		}
	});

	const error = el('p', { class: 'rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700', role: 'alert', hidden: true });
	const guardar = el('button', {
		type: 'submit',
		class: 'rounded-lg bg-marca-700 px-4 py-2.5 text-sm font-semibold text-white hover:bg-marca-800 disabled:opacity-50',
	}, 'Cambiar contraseña');
	const cancelar = el('button', {
		type: 'button', class: 'rounded-lg px-4 py-2.5 text-sm font-medium text-slate-600 hover:bg-slate-100',
	}, 'Cancelar');

	const formulario = el('form', { class: 'space-y-4 p-5', novalidate: true },
		el('div', null,
			el('h2', 'text-lg font-semibold text-slate-900', 'Cambiar contraseña'),
			el('p', 'text-sm text-slate-500',
				'Al cambiarla se cierran las sesiones abiertas en otros teléfonos o computadoras.')),
		actual.bloque,
		nueva.bloque,
		repetir.bloque,
		el('label', 'flex items-center gap-2 text-sm text-slate-700', mostrar, 'Mostrar contraseñas'),
		error,
		el('div', 'flex justify-end gap-2', cancelar, guardar));

	const dialogo = el('dialog', {
		class: 'm-auto max-h-[calc(100dvh-2rem)] w-[calc(100%-2rem)] max-w-md overflow-y-auto rounded-2xl bg-white p-0 shadow-xl backdrop:bg-slate-900/50',
		'aria-label': 'Cambiar contraseña',
	}, formulario);

	cancelar.addEventListener('click', () => dialogo.close());
	dialogo.addEventListener('close', () => dialogo.remove());

	formulario.addEventListener('submit', async (evento) => {
		evento.preventDefault();
		const problema = validarCambio(actual.control.value, nueva.control.value, repetir.control.value);
		if (problema) {
			error.textContent = problema.mensaje;
			error.hidden = false;
			({ actual, nueva, repetir })[problema.campo]?.control.focus();
			return;
		}

		guardar.disabled = true;
		error.hidden = true;
		try {
			const sesion = await cambiarPassword(actual.control.value, nueva.control.value);
			dialogo.close();
			avisar('Contraseña cambiada. Las demás sesiones se cerraron.');
			alCambiar?.(sesion.usuario);
		} catch (e) {
			error.textContent = e.message;
			error.hidden = false;
			guardar.disabled = false;
		}
	});

	document.body.append(dialogo);
	dialogo.showModal();
	actual.control.focus();
}

/** Same limits as the server. Returns {campo, mensaje} for the first problem, or null. */
export function validarCambio(actual, nueva, repetir) {
	if (!actual) {
		return { campo: 'actual', mensaje: 'Escriba su contraseña actual.' };
	}
	if (nueva.length < MINIMO || nueva.length > MAXIMO) {
		return { campo: 'nueva', mensaje: `La contraseña nueva debe tener entre ${MINIMO} y ${MAXIMO} caracteres.` };
	}
	if (nueva === actual) {
		return { campo: 'nueva', mensaje: 'La contraseña nueva debe ser distinta de la actual.' };
	}
	if (nueva !== repetir) {
		return { campo: 'repetir', mensaje: 'Las dos contraseñas nuevas no coinciden.' };
	}
	return null;
}
