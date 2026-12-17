#!/usr/bin/env python3
"""
Loads the initial product catalogue into SAM from the filled-in Excel file
("Catalogo_SAM_para_rellenar.xlsx", sheet "Productos"). Run it ONCE on the
server, with the app running:

    python3 deploy/cargar-catalogo.py Catalogo_SAM_para_rellenar.xlsx

What it does:
  1. Reads the sheet and checks every row BEFORE touching anything.
     Rows marked "No" in "¿Se sigue vendiendo?" are skipped. Empty "STOCK REAL
     HOY" = the product is created with stock 0 (nothing is guessed: the real
     count is loaded later with "+ Entrada"). The old sheet's stock column is
     never used. Empty "Stock mínimo" = 2.
  2. Asks for an ADMIN or SUPER_USER login (the password is not shown).
  3. Skips products that already exist with the same name and presentation,
     so running it twice does not create duplicates.
  4. Shows the list and asks for confirmation.
  5. Creates each product through the app's API (stock 0) and records its
     stock as an ENTRADA "Inventario inicial": the kardex shows who loaded it
     and when, exactly as if it had been typed in the screen (business rule 3).

Only the Python standard library is used (an .xlsx is a zip of XML files), so
nothing has to be installed on the server. Prices are ignored: SAM does not
store them yet.
"""

import argparse
import getpass
import json
import re
import sys
import unicodedata
import urllib.error
import urllib.request
import zipfile
import xml.etree.ElementTree as ET

HOJA = 'Productos'
MOTIVO = 'Inventario inicial'
MINIMO_POR_DEFECTO = 2
NOMBRE_MAXIMO = 150
PRESENTACION_MAXIMO = 100
CANTIDAD_MAXIMA = 1_000_000

NS = {'m': 'http://schemas.openxmlformats.org/spreadsheetml/2006/main'}
NS_REL = '{http://schemas.openxmlformats.org/officeDocument/2006/relationships}id'


# --- reading the .xlsx -------------------------------------------------------

def leer_hoja(ruta, nombre_hoja):
    """Returns the rows of a sheet as lists of strings (empty cells = '')."""
    with zipfile.ZipFile(ruta) as z:
        compartidas = []
        if 'xl/sharedStrings.xml' in z.namelist():
            for si in ET.fromstring(z.read('xl/sharedStrings.xml')).findall('m:si', NS):
                compartidas.append(''.join(t.text or '' for t in si.iter('{%s}t' % NS['m'])))

        libro = ET.fromstring(z.read('xl/workbook.xml'))
        rid = next((h.get(NS_REL) for h in libro.find('m:sheets', NS) if h.get('name') == nombre_hoja), None)
        if rid is None:
            sys.exit(f'El Excel no tiene una hoja llamada "{nombre_hoja}".')
        relaciones = ET.fromstring(z.read('xl/_rels/workbook.xml.rels'))
        destino = next(r.get('Target') for r in relaciones if r.get('Id') == rid)
        ruta_hoja = destino.lstrip('/') if destino.startswith('/') else 'xl/' + destino

        filas = []
        for fila in ET.fromstring(z.read(ruta_hoja)).iter('{%s}row' % NS['m']):
            celdas = {}
            for c in fila.findall('m:c', NS):
                columna = re.match(r'[A-Z]+', c.get('r')).group()
                v = c.find('m:v', NS)
                tipo = c.get('t')
                if tipo == 's' and v is not None:
                    valor = compartidas[int(v.text)]
                elif tipo == 'inlineStr':
                    valor = ''.join(t.text or '' for t in c.iter('{%s}t' % NS['m']))
                else:
                    valor = v.text if v is not None and v.text is not None else ''
                celdas[indice_columna(columna)] = valor.strip()
            if celdas:
                filas.append([celdas.get(i, '') for i in range(max(celdas) + 1)])
        return filas


def indice_columna(letras):
    n = 0
    for letra in letras:
        n = n * 26 + (ord(letra) - ord('A') + 1)
    return n - 1


def normalizar(texto):
    """Lowercase, no accents, single spaces: to match column titles and names."""
    sin_acentos = unicodedata.normalize('NFKD', texto).encode('ascii', 'ignore').decode()
    return ' '.join(sin_acentos.lower().split())


def buscar_columna(cabecera, *empieza_por):
    for i, titulo in enumerate(cabecera):
        if any(normalizar(titulo).startswith(e) for e in empieza_por):
            return i
    sys.exit(f'No encuentro la columna "{empieza_por[0]}" en la fila de títulos.')


def entero(texto):
    """'34', '34.0' -> 34. Anything else -> None."""
    try:
        numero = float(texto.replace(',', '.'))
    except ValueError:
        return None
    return int(numero) if numero.is_integer() else None


def leer_catalogo(ruta):
    filas = leer_hoja(ruta, HOJA)
    if not filas:
        sys.exit('La hoja "Productos" está vacía.')
    cabecera = filas[0]
    col = {
        'nombre': buscar_columna(cabecera, 'nombre'),
        'presentacion': buscar_columna(cabecera, 'presentacion'),
        'stock': buscar_columna(cabecera, 'stock real'),
        'minimo': buscar_columna(cabecera, 'stock minimo'),
        'vende': buscar_columna(cabecera, 'se sigue vendiendo', '¿se sigue vendiendo'),
    }

    productos, omitidos, errores = [], [], []
    for numero, fila in enumerate(filas[1:], start=2):
        celda = lambda clave: fila[col[clave]] if col[clave] < len(fila) else ''
        nombre = ' '.join(celda('nombre').split())
        if not nombre:
            continue
        if normalizar(celda('vende')) in ('no', 'n'):
            omitidos.append(nombre)
            continue

        presentacion = ' '.join(celda('presentacion').split()) or None
        stock = entero(celda('stock'))
        minimo = MINIMO_POR_DEFECTO if celda('minimo') == '' else entero(celda('minimo'))

        problemas = []
        if len(nombre) > NOMBRE_MAXIMO:
            problemas.append(f'nombre de más de {NOMBRE_MAXIMO} letras')
        if presentacion and len(presentacion) > PRESENTACION_MAXIMO:
            problemas.append(f'presentación de más de {PRESENTACION_MAXIMO} letras')
        if celda('stock') == '':
            stock = 0  # not counted yet: created with stock 0, loaded later with "+ Entrada"
        elif stock is None or not 0 <= stock <= CANTIDAD_MAXIMA:
            problemas.append(f'STOCK REAL HOY no es un número entero válido ("{celda("stock")}")')
        if minimo is None or not 0 <= minimo <= CANTIDAD_MAXIMA:
            problemas.append(f'Stock mínimo no es un número entero válido ("{celda("minimo")}")')
        if problemas:
            errores.append(f'  Fila {numero} ({nombre}): ' + '; '.join(problemas))
            continue
        productos.append({'fila': numero, 'nombre': nombre, 'presentacion': presentacion,
                          'stock': stock, 'minimo': minimo})

    claves = {}
    for p in productos:
        clave = (normalizar(p['nombre']), normalizar(p['presentacion'] or ''))
        if clave in claves:
            errores.append(f'  Fila {p["fila"]} ({p["nombre"]}): repetido (igual que la fila {claves[clave]})')
        claves.setdefault(clave, p['fila'])
    return productos, omitidos, errores


# --- talking to SAM ----------------------------------------------------------

class Sam:
    def __init__(self, url):
        self.url = url.rstrip('/')
        self.token = None

    def pedir(self, metodo, ruta, cuerpo=None):
        datos = json.dumps(cuerpo).encode() if cuerpo is not None else None
        peticion = urllib.request.Request(self.url + ruta, data=datos, method=metodo)
        peticion.add_header('Accept', 'application/json')
        if datos is not None:
            peticion.add_header('Content-Type', 'application/json')
        if self.token:
            peticion.add_header('Authorization', f'Bearer {self.token}')
        try:
            with urllib.request.urlopen(peticion, timeout=30) as respuesta:
                texto = respuesta.read().decode()
                return json.loads(texto) if texto else None
        except urllib.error.HTTPError as e:
            detalle = e.read().decode(errors='replace')
            try:
                detalle = json.loads(detalle).get('detail') or detalle
            except (ValueError, AttributeError):
                pass
            raise RuntimeError(f'{e.code}: {detalle}') from None
        except urllib.error.URLError as e:
            raise RuntimeError(f'no se pudo conectar con {self.url} ({e.reason}). ¿Está SAM arrancado?') from None

    def entrar(self, usuario, password):
        respuesta = self.pedir('POST', '/api/auth/login', {'username': usuario, 'password': password})
        self.token = respuesta['token']
        return respuesta['usuario']


def main():
    parser = argparse.ArgumentParser(description='Carga el catálogo inicial de productos en SAM desde el Excel.')
    parser.add_argument('excel', help='el Excel rellenado (hoja "Productos")')
    parser.add_argument('--url', default='http://localhost:8080',
                        help='dirección de SAM (por defecto http://localhost:8080, la app en esta misma VM)')
    args = parser.parse_args()

    productos, omitidos, errores = leer_catalogo(args.excel)
    if errores:
        print('No se ha cargado nada. Corrija estas filas del Excel y vuelva a ejecutar el script:')
        print('\n'.join(errores))
        sys.exit(1)
    if not productos:
        sys.exit('No hay ningún producto para cargar.')

    sam = Sam(args.url)
    print(f'SAM: {sam.url}')
    usuario = input('Usuario de SAM (ADMIN o SUPER_USER): ').strip()
    try:
        cuenta = sam.entrar(usuario, getpass.getpass('Contraseña (no se ve al escribir): '))
        if cuenta.get('rol') not in ('ADMIN', 'SUPER_USER'):
            sys.exit('Esa cuenta no puede crear productos: hace falta una cuenta ADMIN o SUPER_USER.')
        existentes = sam.pedir('GET', '/api/productos?incluirInactivos=true')
    except RuntimeError as e:
        sys.exit(f'Error: {e}')

    ya = {(normalizar(p['nombre']), normalizar(p.get('presentacion') or '')): p['codigoSku'] for p in existentes}
    nuevos = [p for p in productos if (normalizar(p['nombre']), normalizar(p['presentacion'] or '')) not in ya]
    repetidos = [p for p in productos if p not in nuevos]

    print()
    print(f'Se van a crear {len(nuevos)} productos (firmados por {cuenta["nombre"]}):')
    for p in nuevos:
        presentacion = f' · {p["presentacion"]}' if p['presentacion'] else ''
        print(f'  {p["nombre"]}{presentacion}  →  stock {p["stock"]}, mínimo {p["minimo"]}')
    if repetidos:
        print(f'Ya existen en SAM y no se tocan ({len(repetidos)}):')
        for p in repetidos:
            print(f'  {p["nombre"]} ({ya[(normalizar(p["nombre"]), normalizar(p["presentacion"] or ""))]})')
    if omitidos:
        print(f'No se cargan porque ya no se venden ({len(omitidos)}): ' + ', '.join(omitidos))
    if not nuevos:
        print('Nada que hacer.')
        return
    if input('\n¿Crear estos productos? Escriba SI para continuar: ').strip().upper() != 'SI':
        print('Cancelado. No se ha creado nada.')
        return

    creados = 0
    for p in nuevos:
        try:
            producto = sam.pedir('POST', '/api/productos', {
                'nombre': p['nombre'], 'presentacion': p['presentacion'], 'stockMinimo': p['minimo']})
            if p['stock'] > 0:
                sam.pedir('POST', '/api/inventario/movimientos', {
                    'productoId': producto['id'], 'clienteId': None, 'tipoMovimiento': 'ENTRADA',
                    'cantidad': p['stock'], 'motivo': MOTIVO})
        except RuntimeError as e:
            print(f'Error con "{p["nombre"]}": {e}')
            print(f'Se pararon los demás. Creados hasta ahora: {creados}. '
                  'Al volver a ejecutar el script, los ya creados se saltan solos.')
            sys.exit(1)
        creados += 1
        print(f'  ✓ {producto["codigoSku"]} {p["nombre"]}: stock {p["stock"]}')
    print(f'\nListo: {creados} productos creados.')
    sin_stock = [p['nombre'] for p in nuevos if p['stock'] == 0]
    if sin_stock:
        print(f'{len(sin_stock)} quedaron con stock 0: cuente lo que hay y cárguelo en SAM con «+ Entrada».')


if __name__ == '__main__':
    main()
