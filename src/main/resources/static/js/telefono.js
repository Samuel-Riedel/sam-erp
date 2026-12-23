/**
 * Phone numbers with a country code. Customers are stored as
 * "+<code> <local number>", e.g. "+504 9876-5432" or "+34 600 000 000", so
 * WhatsApp and calls work for any country. Honduras (+504) is the default;
 * old numbers saved without a code are read as Honduran.
 *
 * Pure functions (no DOM), so they can be checked without a browser.
 */

export const PREFIJO_HONDURAS = '504';

/** Countries offered in the form. Honduras first, then Central America, then the rest. */
export const PAISES = [
	{ prefijo: '504', nombre: 'Honduras' },
	{ prefijo: '502', nombre: 'Guatemala' },
	{ prefijo: '503', nombre: 'El Salvador' },
	{ prefijo: '505', nombre: 'Nicaragua' },
	{ prefijo: '506', nombre: 'Costa Rica' },
	{ prefijo: '507', nombre: 'Panamá' },
	{ prefijo: '501', nombre: 'Belice' },
	{ prefijo: '52', nombre: 'México' },
	{ prefijo: '1', nombre: 'Estados Unidos / Canadá' },
	{ prefijo: '34', nombre: 'España' },
	{ prefijo: '57', nombre: 'Colombia' },
	{ prefijo: '58', nombre: 'Venezuela' },
	{ prefijo: '593', nombre: 'Ecuador' },
	{ prefijo: '51', nombre: 'Perú' },
	{ prefijo: '56', nombre: 'Chile' },
	{ prefijo: '54', nombre: 'Argentina' },
	{ prefijo: '55', nombre: 'Brasil' },
	{ prefijo: '53', nombre: 'Cuba' },
	{ prefijo: '49', nombre: 'Alemania' },
	{ prefijo: '33', nombre: 'Francia' },
	{ prefijo: '39', nombre: 'Italia' },
	{ prefijo: '44', nombre: 'Reino Unido' },
];

/** Value of the "another country" choice in the form: the code is typed by hand. */
export const OTRO_PAIS = 'otro';

const PATRON_LOCAL = /^[0-9 ()-]*$/;
const MAX_DIGITOS = 15; // international limit (E.164), code included
const MAX_TEXTO = 30; // column clientes.telefono

/**
 * Splits a stored phone into {prefijo, local}.
 * "+504 9876-5432" → {504, "9876-5432"}; "+34600000000" → {34, "600000000"};
 * "9876-5432" (old, no code) → {504, "9876-5432"}; empty → {504, ""}.
 */
export function separarTelefono(telefono) {
	const texto = String(telefono ?? '').trim();
	if (!texto.startsWith('+')) {
		return { prefijo: PREFIJO_HONDURAS, local: texto };
	}
	const conEspacio = /^\+(\d{1,4})\s+(.*)$/.exec(texto);
	if (conEspacio) {
		return { prefijo: conEspacio[1], local: conEspacio[2].trim() };
	}
	// No space: take the longest known country code.
	const digitos = texto.slice(1);
	const conocido = PAISES.map((p) => p.prefijo)
		.filter((p) => digitos.startsWith(p))
		.sort((a, b) => b.length - a.length)[0];
	const prefijo = conocido ?? digitos.slice(0, 3);
	return { prefijo, local: digitos.slice(prefijo.length) };
}

/**
 * Checks a code + local number and returns the text to store, or a Spanish
 * error. An empty local number means "no phone" (the field is optional).
 * @returns {{telefono: string|null} | {error: string}}
 */
export function unirTelefono(prefijo, local) {
	const numero = String(local ?? '').trim();
	if (!numero) {
		return { telefono: null };
	}
	const codigo = String(prefijo ?? '').trim().replace(/^\+/, '');
	if (!/^\d{1,4}$/.test(codigo)) {
		return { error: 'Escriba el código del país: de 1 a 4 números, por ejemplo 34 para España.' };
	}
	if (!PATRON_LOCAL.test(numero)) {
		return { error: 'El teléfono solo puede tener números, espacios, guiones y paréntesis. Elija el país en la lista.' };
	}
	const digitos = numero.replace(/\D/g, '');
	if (codigo === PREFIJO_HONDURAS && digitos.length !== 8) {
		return { error: 'Los teléfonos de Honduras tienen 8 números, por ejemplo 9876-5432.' };
	}
	if (digitos.length < 4 || codigo.length + digitos.length > MAX_DIGITOS) {
		return { error: 'El número no parece completo. Revíselo y revise el país elegido.' };
	}
	// Honduran numbers always look the same: 9876-5432.
	const bonito = codigo === PREFIJO_HONDURAS ? `${digitos.slice(0, 4)}-${digitos.slice(4)}` : numero;
	const telefono = `+${codigo} ${bonito}`;
	if (telefono.length > MAX_TEXTO) {
		return { error: 'El teléfono es demasiado largo (máximo 30 caracteres).' };
	}
	return { telefono };
}

/**
 * Digits only, with the country code, for wa.me and tel: links.
 * "+504 9876-5432" → "50498765432"; "+34 600 000 000" → "34600000000";
 * old "9876 5432" (no code, 8 digits) → "50498765432". Null when missing or
 * too short to be real.
 */
export function numeroInternacional(telefono) {
	const texto = String(telefono ?? '').trim();
	const digitos = texto.replace(/\D/g, '');
	if (texto.startsWith('+')) {
		return digitos.length >= 8 ? digitos : null;
	}
	if (digitos.length === 8) {
		return PREFIJO_HONDURAS + digitos;
	}
	return digitos.length >= 10 ? digitos : null;
}

/**
 * Link that opens a WhatsApp chat with {@code numero} (digits with country
 * code, see numeroInternacional) and an optional ready-to-send message.
 * On a computer it goes straight to WhatsApp Web; on a phone or tablet to the
 * WhatsApp app (WhatsApp Web does not work there).
 */
export function enlaceWhatsApp(numero, mensaje = '', esMovil = pareceMovil()) {
	const texto = mensaje ? encodeURIComponent(mensaje) : '';
	if (esMovil) {
		return `https://wa.me/${numero}${texto ? `?text=${texto}` : ''}`;
	}
	// Without a number WhatsApp asks which chat to send the text to.
	const consulta = [numero && `phone=${numero}`, texto && `text=${texto}`].filter(Boolean).join('&');
	return `https://web.whatsapp.com/send?${consulta}`;
}

/** Same name for every WhatsApp link, so the PC reuses one WhatsApp Web tab instead of opening many. */
export const PESTANA_WHATSAPP = 'sam-whatsapp';

function pareceMovil() {
	const nav = globalThis.navigator;
	if (!nav) {
		return false;
	}
	if (nav.userAgentData && typeof nav.userAgentData.mobile === 'boolean') {
		return nav.userAgentData.mobile;
	}
	// iPadOS reports itself as a Mac, but has a touch screen.
	return /Android|iPhone|iPad|iPod|Mobile/i.test(nav.userAgent ?? '')
		|| (/Macintosh/.test(nav.userAgent ?? '') && (nav.maxTouchPoints ?? 0) > 1);
}
