#!/usr/bin/env python3
"""Generates SAM's icons (SVG + PNG) from one geometry definition.

Run from the project root:  python3 scripts/generar_iconos.py
Output goes to src/main/resources/static/img/ and is committed, like css/app.css.

Why a script instead of an image tool: the server has no fonts and no image
libraries, so the letters "SAM" are drawn as strokes (no font needed, the icon
looks the same on every phone) and the PNGs are rasterised here with only the
Python standard library (signed distance fields give smooth, anti-aliased edges).

Files:
  icono.svg               favicon / login logo (rounded corners)
  icono-192.png           manifest icon (Android)
  icono-512.png           manifest icon (Android splash, desktop)
  icono-maskable-512.png  full-bleed version: Android crops it to its own shape
  apple-touch-icon.png    180x180 full-bleed, iOS rounds the corners itself
"""
import math
import struct
import zlib
from pathlib import Path

DESTINO = Path(__file__).resolve().parent.parent / "src/main/resources/static/img"

FONDO = "#0f766e"     # marca-700
BURBUJA_1 = "#5eead4"  # teal-300
BURBUJA_2 = "#99f6e4"  # teal-200
LETRAS = "#ffffff"
GROSOR = 3.6           # stroke width of the letters (64-unit space)
RX = ' rx="14"'

# Everything is drawn in a 64x64 space.
BURBUJAS = [((45, 17), 5, BURBUJA_1), ((52, 27.5), 3, BURBUJA_2)]
# "SAM": each stroke is a list of segments; a segment is a line (2 points) or a cubic Bézier (4 points).
TRAZOS = [
    # S
    [((17.2, 30.6), (15.8, 28.0), (9.4, 27.9), (9.4, 32.2)),
     ((9.4, 32.2), (9.4, 36.0), (17.4, 35.4), (17.4, 39.7)),
     ((17.4, 39.7), (17.4, 44.5), (10.6, 44.3), (8.9, 41.7))],
    # A
    [((23.0, 44.0), (27.6, 28.3)), ((27.6, 28.3), (32.2, 44.0))],
    [((24.6, 38.8), (30.6, 38.8))],
    # M
    [((37.8, 44.0), (37.8, 28.4)), ((37.8, 28.4), (42.0, 37.4)),
     ((42.0, 37.4), (46.2, 28.4)), ((46.2, 28.4), (46.2, 44.0))],
]


# ---------------------------------------------------------------- SVG output

def _svg(redondeado: bool, escala: float) -> str:
    """escala < 1 shrinks the content towards the centre (safe zone of maskable icons)."""
    def p(x, y):
        return f"{32 + (x - 32) * escala:.2f} {32 + (y - 32) * escala:.2f}"

    partes = ['<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64">',
              f'  <rect width="64" height="64"{RX if redondeado else ""} fill="{FONDO}"/>']
    for (cx, cy), r, color in BURBUJAS:
        x, y = p(cx, cy).split()
        partes.append(f'  <circle cx="{x}" cy="{y}" r="{r * escala:.2f}" fill="{color}"/>')
    trazos = []
    for trazo in TRAZOS:
        d = "M" + p(*trazo[0][0])
        for seg in trazo:
            d += (" L" + p(*seg[1])) if len(seg) == 2 else (" C" + ", ".join(p(*q) for q in seg[1:]))
        trazos.append(d)
    partes.append(f'  <path d="{" ".join(trazos)}" fill="none" stroke="{LETRAS}" '
                  f'stroke-width="{GROSOR * escala:.2f}" stroke-linecap="round" stroke-linejoin="round"/>')
    partes.append("</svg>")
    return "\n".join(partes) + "\n"


# ---------------------------------------------------------------- PNG output

def _rgb(hexa):
    return tuple(int(hexa[i:i + 2], 16) for i in (1, 3, 5))


def _bezier(p0, p1, p2, p3, pasos=24):
    pts = []
    for i in range(pasos + 1):
        t = i / pasos
        u = 1 - t
        pts.append((u ** 3 * p0[0] + 3 * u * u * t * p1[0] + 3 * u * t * t * p2[0] + t ** 3 * p3[0],
                    u ** 3 * p0[1] + 3 * u * u * t * p1[1] + 3 * u * t * t * p2[1] + t ** 3 * p3[1]))
    return pts


def _segmentos():
    """All letter strokes flattened to straight segments."""
    segs = []
    for trazo in TRAZOS:
        for seg in trazo:
            pts = list(seg) if len(seg) == 2 else _bezier(*seg)
            segs += list(zip(pts, pts[1:]))
    return segs


def _dist_segmento(px, py, a, b):
    ax, ay = a
    dx, dy = b[0] - ax, b[1] - ay
    largo2 = dx * dx + dy * dy
    t = 0.0 if largo2 == 0 else max(0.0, min(1.0, ((px - ax) * dx + (py - ay) * dy) / largo2))
    return math.hypot(px - ax - t * dx, py - ay - t * dy)


def _dist_rect_redondeado(px, py, radio):
    # Square 0..64 with rounded corners; negative inside.
    qx = abs(px - 32) - (32 - radio)
    qy = abs(py - 32) - (32 - radio)
    return math.hypot(max(qx, 0), max(qy, 0)) + min(max(qx, qy), 0) - radio


def _png(tamano: int, redondeado: bool, escala: float) -> bytes:
    px_por_unidad = tamano / 64
    segs = _segmentos()
    fondo, letras = _rgb(FONDO), _rgb(LETRAS)
    burbujas = [((cx, cy), r, _rgb(c)) for (cx, cy), r, c in BURBUJAS]

    def cobertura(distancia):  # distance in 64-units -> pixel coverage 0..1
        return max(0.0, min(1.0, 0.5 - distancia * px_por_unidad))

    filas = []
    for j in range(tamano):
        fila = bytearray([0])  # PNG filter type 0
        for i in range(tamano):
            x = (i + 0.5) / px_por_unidad
            y = (j + 0.5) / px_por_unidad
            # Background: rounded or full bleed
            alfa = cobertura(_dist_rect_redondeado(x, y, 14)) if redondeado else 1.0
            r, g, b = fondo
            # Content is drawn in the (possibly shrunk) content space
            cx_, cy_ = 32 + (x - 32) / escala, 32 + (y - 32) / escala
            for (bx, by), radio, color in burbujas:
                c = cobertura((math.hypot(cx_ - bx, cy_ - by) - radio) * escala)
                if c:
                    r, g, b = (r + (color[0] - r) * c, g + (color[1] - g) * c, b + (color[2] - b) * c)
            if 6 < cx_ < 52 and 24 < cy_ < 48:
                d = min(_dist_segmento(cx_, cy_, a, bb) for a, bb in segs) - GROSOR / 2
                c = cobertura(d * escala)
                if c:
                    r, g, b = (r + (letras[0] - r) * c, g + (letras[1] - g) * c, b + (letras[2] - b) * c)
            fila += bytes((round(r), round(g), round(b), round(alfa * 255)))
        filas.append(bytes(fila))

    def bloque(tipo, datos):
        return struct.pack(">I", len(datos)) + tipo + datos + struct.pack(">I", zlib.crc32(tipo + datos))

    return (b"\x89PNG\r\n\x1a\n"
            + bloque(b"IHDR", struct.pack(">IIBBBBB", tamano, tamano, 8, 6, 0, 0, 0))
            + bloque(b"IDAT", zlib.compress(b"".join(filas), 9))
            + bloque(b"IEND", b""))


MASKABLE = 0.78  # content inside the central 80 % circle Android keeps

if __name__ == "__main__":
    DESTINO.mkdir(parents=True, exist_ok=True)
    (DESTINO / "icono.svg").write_text(_svg(True, 1.0))
    for nombre, tamano, redondeado, escala in [
        ("icono-192.png", 192, True, 1.0),
        ("icono-512.png", 512, True, 1.0),
        ("icono-maskable-512.png", 512, False, MASKABLE),
        ("apple-touch-icon.png", 180, False, 0.9),
    ]:
        (DESTINO / nombre).write_bytes(_png(tamano, redondeado, escala))
        print("escrito", nombre)
