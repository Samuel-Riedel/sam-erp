# SAM — Guía Oficial de Diseño UX/UI (Estilo Treinta)

> **Propósito:** Documento fuente de verdad de UX/UI para **SAM** (inventario, ventas y recompras en Honduras).
> - **Enfoque Mobile-First:** El diseño móvil aprobado es la **base intocable** del sistema.
> - **PC / Escritorio (`md:` / `lg:`):** Cada pantalla indica únicamente cómo aprovecha el espacio extra en computadora sin cambiar reglas, textos ni colores del diseño móvil.
> - **Reglas técnicas inviolables:** Todo debe respetar las 6 Reglas de Oro de `CLAUDE.md` (zona horaria `America/Tegucigalpa`, stock `>= 0`, kardex inmutable, alertas de recompra sin duplicados, códigos `CLI-XXXX` / prefijos de categoría, roles `SUPER_USER > ADMIN > USER`), Vanilla ES Modules, Tailwind CSS v4 (`npm run css`) y **cero `innerHTML`**.

---

## Mockups de Referencia Visual

- **Móvil (aprobado):** [`docs/sam_ux_treinta_mockup_final.jpg`](./sam_ux_treinta_mockup_final.jpg)
- **PC / Escritorio (aprobado):** [`docs/sam_ux_pc_mockup.jpg`](./sam_ux_pc_mockup.jpg)

---

## 1. Sistema Visual y Lenguaje

### Apariencia: paletas y modo claro / oscuro
En `Más` (móvil) y al pie del menú lateral (PC) se elige entre **17 paletas** y **Claro / Oscuro**. Se guarda en el aparato (`localStorage`: `sam.tema`, `sam.modo`); por defecto `treinta` y claro.
Paletas: `treinta`, `azul`, `esmeralda`, `caribe`, `indigo`, `coral`, `lima`, `naranja`, `oceano-sol`, `menta-lavanda`, `terracota-oliva`, `fucsia-indigo`, `cielo-limon`, `bosque-dorado`, `uva-turquesa`, `rojo-comercial`, `sam-clasico` (el teal original).

- **Colores:** definidos solo en `src/main/frontend/app.css` (CSS puro con `data-tema` / `data-modo` en `<html>`; sin estilos inline, por la CSP).
- **En las pantallas se usan roles, no colores fijos:** `bg-fondo`, `bg-superficie`, `bg-superficie-alt`, `border-borde`, `text-tinta`, `text-tenue`, `bg-cta`, `bg-barra`, `bg-pill`, `ring-elegido`, `bg-badge`, `text-acento`, `bg-acento-suave`; `marca-700` para botones sólidos con texto blanco.
- **Estados semánticos:**
  - Stock normal: `text-marca-800` o `text-slate-900`
  - Stock bajo / para hoy: `bg-amber-50 text-amber-800 ring-amber-200`
  - Agotado / atrasado: `bg-red-50 text-red-700 ring-red-200`
  - WhatsApp: `bg-green-600 text-white` (o botón outline verde con ícono verde)
- **Tamaños táctiles:** Botones y controles principales de al menos `44px` de alto (`h-11` / `py-2.5`–`py-3`) para usar cómodamente con una sola mano.
- **Placeholders de foto (`fotos.js`):** sin foto (`imagenVersion === 0`), recuadro `rounded-xl` con iniciales, nunca `null`; uno de 6 tonos pastel (con versión oscura) según la categoría, o el nombre si no tiene.

### Vocabulario de tienda (adiós jerga de bodega/contabilidad)
| Antes en SAM | Nuevo texto estándar |
| :--- | :--- |
| `− Salida` / `− Vender varios` | **Vender** / **Nueva venta** *(dejar «Ajuste / salida manual» solo dentro de la ficha del producto)* |
| `+ Entrada` / `+ Entrada de varios` | **+ Stock** / **Recibir stock** |
| `Kardex` | **Historial** *(puede indicar «Kardex» como subtítulo informativo)* |
| `Motivo (opcional)` | **Nota (opcional)** *(colapsable bajo «+ Agregar nota»)* |

---

## 2. Shell y Navegación

### Base Móvil (intocable)
- **Barra superior (`header`):** Título de la pantalla + fecha/hora de Honduras discreta + pastilla con el nombre del usuario.
  - **Botón volver (`←`, solo móvil `md:hidden`):** Pensado especialmente para iPhone (PWA sin botón físico atrás). En `#/mas`, mostrar `←` para volver a la última pestaña visitada (`Inicio`, `Inventario`, `Vender` o `Clientes`); y en cualquier subpantalla de `Más` (*Resumen de ventas*, *Historial*, *Usuarios*), mostrar `←` para volver a `#/mas` (o a `#/inventario` si se abrió *Historial* desde un producto). Así el usuario nunca se siente atrapado.
- **Barra inferior fija (`#nav-inferior`, 5 pestañas exactas):**
  1. **Inicio** (`#/inicio`)
  2. **Inventario** (`#/inventario`)
  3. **Vender** (`#/vender`) — **botón central protagonista**, círculo/pastilla elevada en `bg-cta text-cta-texto` con ícono de carrito/canasta.
  4. **Clientes** (`#/clientes`)
  5. **Más** (`#/mas`) — vista menú limpia con accesos a:
     - *Resumen de ventas* (`#/resumen`)
     - *Historial de movimientos / Kardex* (`#/kardex`)
     - *Categorías* (solo `ADMIN` y `SUPER_USER`)
     - *Usuarios* (solo `ADMIN` y `SUPER_USER`)
     - *Apariencia*, *Cambiar contraseña* y *Cerrar sesión*
- **Indicador de ventana activa en móvil (aprobado — Opción A «Pastilla suave»):**
  - Pestañas normales (`Inicio`, `Inventario`, `Clientes`, `Más`): el ícono activo queda envuelto en una cápsula redondeada (`48×28 px`, `rounded-full`) con fondo suave del color del tema (`color-mix` de `--s-acento` sobre `--s-superficie`: ~14 % en Claro, ~18 % en Oscuro), ícono en `--s-acento` con trazo reforzado (`stroke-width: 2.3`) y etiqueta en negrita (`font-bold`) en `--s-acento`. Al abrir subpantallas de `Más` (*Resumen*, *Historial*, *Usuarios*), la pestaña `Más` mantiene este estado activo.
  - Botón central **Vender** cuando está activo (`#/vender`): el círculo elevado conserva `bg-cta text-cta-texto`, gana un aro exterior del color del tema (`--s-acento`) separado por el borde de superficie (`--s-superficie`) + ligero realce de escala (respetando `prefers-reduced-motion`), y la etiqueta `Vender` cambia a negrita en `--s-acento`.
  - Respuesta táctil discreta al pulsar (`active:scale-95`, respetando `prefers-reduced-motion`).
  - Funciona automáticamente en las **17 paletas** y en **Claro / Oscuro** usando los tokens del tema (sin colores fijos ni estilos inline).

### Adaptación en PC (`md:` / `lg:`)
- La barra inferior desaparece (`md:hidden`) y se usa el **menú lateral izquierdo fijo (`#nav-lateral`, `w-60` o `w-64`)**.
- En PC no es necesario esconder pantallas dentro de `Más`: el sidebar muestra todas las secciones visibles según rol:
  - Botón destacado arriba del menú: **`+ Nueva venta`** (`#/vender`) en `bg-cta text-cta-texto` (con aro `ring-acento` cuando está activo).
  - Enlaces principales: *Inicio*, *Inventario*, *Clientes*, *Resumen de ventas*, *Historial*, y *Usuarios* (solo `ADMIN` / `SUPER_USER`). El enlace activo muestra fondo `bg-acento-suave`, ícono y texto en `--s-acento` y negrita (`font-semibold` / `font-bold`).
  - Pie del sidebar: *Apariencia*, *Cambiar contraseña* y *Cerrar sesión*.
- Contenedor principal con ancho máximo cómodo (`max-w-7xl mx-auto`) para evitar tarjetas estiradas en monitores grandes.

---

## 3. Pantalla `Inicio` (`#/inicio`)

### Base Móvil (intocable)
1. **Encabezado de saludo:** `"Hola, <Nombre>"` + subtítulo `"<Día> · Honduras"` y pastilla de usuario.
2. **Dos botones grandes de acción inmediata (lado a lado):**
   - Izquierda (primario teal sólido): **`+ Nueva venta`** → navega a `#/vender`.
   - Derecha (blanco con borde teal): **`+ Recibir stock`** → abre el flujo visual de entrada de mercadería.
3. **Franja compacta de pulso del día (2 tarjetas):**
   - **`Ventas hoy`** (consulta `GET /api/inventario/ventas/resumen?desde=HOY&hasta=HOY`, excluyendo ajustes manuales, tocable → `#/resumen`).
   - **`Stock bajo`** (coincide con el contador `Bajo` de `Inventario`: activos con `stockActual > 0` y `stockBajo`, en ámbar si `> 0`, tocable → `#/inventario?filtro=bajo`; si además hay agotados, mostrar una línea discreta roja `"X agotados"` y si solo hay agotados abrir `#/inventario?filtro=agotados`).
4. **Panel `Clientes por contactar` (recompras pendientes):**
   - Encabezado con contador en badge.
   - Cada tarjeta muestra nombre + `(CLI-XXXX)`, badge de urgencia (`Atrasado` rojo / `Hoy` ámbar / `Próximo` celeste), último producto y cantidad.
   - Botones de acción claros: **`WhatsApp`**, **`Venderle`** (nuevo botón teal sólido que abre `#/vender?cliente={clienteId}&producto={productoId}&cantidad={cantidad}`), más `Llamar` / `Marcar contactado` accesibles sin saturar.

### Adaptación en PC (`md:` / `lg:`)
- **Fila superior combinada (`lg:grid-cols-4`):** Los 2 botones de acción (`+ Nueva venta`, `+ Recibir stock`) y las 2 tarjetas de pulso (`Ventas hoy`, `Stock bajo`) conviven en una sola franja horizontal equilibrada.
- **Panel `Clientes por contactar`:** Las tarjetas de clientes se organizan en **cuadrícula de 2 columnas (`lg:grid-cols-2`)** dentro de un contenedor limpio para aprovechar el ancho sin líneas interminables de texto.

---

## 4. Pantalla `Vender` (`#/vender`) — Punto de Venta estilo Treinta

Reemplaza la fricción de elegir entre «salida de 1 producto» o «vender varios». Todo se guarda en una sola transacción atómica mediante `POST /api/inventario/pedidos`.

### Base Móvil (intocable — Flujo en 2 pasos + Confirmación)
- **Paso 1 — Catálogo visual (`Nueva venta`):**
  - Arriba: buscador redondeado (`Buscar producto...`) + botón discreto para alternar entre **Cuadrícula** (por defecto) y **Lista**.
  - Debajo: **pastillas horizontales desplazables de categorías** (`Todas`, `Casa`, `Vehículos`, `Ropa`…), en vez de `<select>`.
  - **Cuadrícula de 2 columnas:** foto arriba (`aspect-[4/3]` para que quepan más productos en pantalla sin desperdiciar altura), nombre, presentación y stock. **Orden inteligente:** productos con stock disponible primero (orden alfabético) y los `Agotado` (`stockActual === 0`) siempre al final.
  - **1 toque suma `+1`:** tocar la tarjeta agrega 1 unidad. Si ya está en la canasta, se resalta con borde `ring-2 ring-marca-600`, badge circular teal con el número arriba a la derecha y controles `− [n] +` abajo (tocar el número permite digitar cantidad exacta). Si `stockActual === 0`, tarjeta atenuada con etiqueta `Agotado`.
  - **Barra flotante fija:** aparece solo con `>= 1` producto elegido: **`Ver canasta · X uds`** a la izquierda y **`Continuar →`** a la derecha. En móvil se ubica sobre la barra inferior y en tablet/PC mediano (`md:`–`lg:`) baja a `md:bottom-4`; el catálogo añade padding inferior amplio (`pb-36 md:pb-24 lg:pb-0`) para que la última fila y sus botones `− [n] +` nunca queden tapados.
- **Paso 2 — `Confirmar venta` (Canasta):**
  - Flecha `←` para volver al catálogo conservando lo elegido.
  - Tarjeta de ítems elegidos (miniatura, nombre, presentación, stepper `− [n] +` y quitar).
  - Tarjeta **`Cliente (opcional)`** reutilizando `crearSelectorCliente` (búsqueda + `+ Cliente nuevo` inline) con aviso `"Próxima recompra en X días"`.
  - Enlace discreto **`+ Agregar nota (opcional)`** que despliega el campo `motivo` solo si hace falta.
  - Botón principal abajo: **`Confirmar venta (X uds)`** + pista sutil `"Listo para compartir por WhatsApp"`.
  - **Confirmación previa antes de guardar (protege el kardex inmutable):** al pulsar `Confirmar venta`, mostrar diálogo `confirmar(...)` con resumen claro (*"¿Confirmar esta venta?"*, productos/unidades y cliente o *"Sin cliente"*) y botones `Cancelar` / `Sí, registrar venta`. Solo al confirmar se envía `POST /api/inventario/pedidos`.
- **Paso 3 — Pantalla de éxito (`Venta registrada`):**
  - Resumen limpio de lo vendido con 3 acciones:
    1. **`Compartir por WhatsApp`** (arma el detalle de productos/cantidades usando `telefono.js`: abre WhatsApp al número del cliente si tiene teléfono, o permite copiar/abrir WhatsApp para elegir contacto).
    2. **`Nueva venta`** (limpia y vuelve al Paso 1).
    3. **`Ir al Inicio`**.
- **Pre-carga por URL:** `#/vender?cliente={id}&producto={id}&cantidad={n}` preselecciona cliente y suma el producto a la canasta respetando el stock disponible.

### Adaptación en PC (`lg:`) — Pantalla dividida estilo Treinta Web
- En pantallas `lg:` (`>= 1024px`), **Paso 1 y Paso 2 se muestran simultáneamente en pantalla dividida** (`lg:grid-cols-[1fr_380px]` o `lg:grid-cols-[1fr_400px]`):
  - **Columna izquierda (Catálogo):** Buscador + toggle Cuadrícula/Lista + pastillas de categorías + cuadrícula de **3 columnas** (`lg:grid-cols-3`, hasta `xl:grid-cols-4`). No se muestra la barra flotante inferior.
  - **Columna derecha fija (`sticky`, panel de Canasta):** Siempre visible con el título `Canasta`, la lista de productos elegidos con `− [n] +`, el bloque `Cliente (opcional)`, el enlace `+ Agregar nota (opcional)` y el botón grande **`Confirmar venta (X uds)`**. Si está vacía, muestra un estado vacío amable (*"Toca un producto a la izquierda para empezar la venta"*).
- El **Paso 3 (Venta registrada)** aparece como modal centrado limpio con el botón de **WhatsApp Web** y **Nueva venta**.

---

## 5. Pantalla `Inventario` (`#/inventario`)

### Base Móvil (intocable)
- **Encabezado:** Título `Inventario` + botón primario **`+ Nuevo`** (solo `ADMIN`/`SUPER_USER`) y botón **`+ Recibir stock`** (abre el modo entrada reutilizando el catálogo visual).
- **Buscador:** `Buscar producto...`
- **3 contadores/filtros tocables:** **`Todos (N)`**, **`Bajo (N)`** (ámbar), **`Agotados (N)`** (rojo). *(El filtro `Incluir inactivos` queda discreto solo para `ADMIN`/`SUPER_USER`.)*
- **Pastillas horizontales de categorías:** `Todas`, `Casa`, `Vehículos`…
- **Tarjetas limpias (sin 4 botones por fila):**
  - Izquierda: foto/placeholder cuadrado.
  - Centro: nombre + `SKU · Presentación` + badge `Stock bajo` / `Agotado` si aplica.
  - Derecha: **número de stock grande con color semáforo** + **1 solo botón rápido: `+ Stock`**.
- **Tocar la tarjeta del producto** abre una hoja/modal ordenada con las demás acciones:
  - `+ Sumar stock`
  - `Ajuste / salida manual` (para mermas o correcciones)
  - `Editar producto` (solo `ADMIN`/`SUPER_USER`)
  - `Ver historial (Kardex)`
- **Stock inicial en 1 paso (Frontend + Backend):**
  - Al crear un producto (`+ Nuevo`), ofrecer campo opcional **`Stock inicial`** (`0` por defecto).
  - En backend (`CrearProductoRequest` + `InventarioService.crearProducto`), si `stockInicial > 0`, dentro de la misma `@Transactional` se crea el producto y se registra automáticamente una `ENTRADA` con motivo `"Stock inicial"` a nombre del usuario autenticado (Regla 3 intacta).

### Adaptación en PC (`md:` / `lg:`)
- **Barra de herramientas compacta:** Buscador, contadores (`Todos / Bajo / Agotados`) y pastillas de categoría ordenados en máximo 2 filas limpias sin ocupar media pantalla.
- **Listado optimizado para escritorio:** Tabla limpia (o cuadrícula de 2 columnas con mucha claridad) mostrando foto, producto/SKU, categoría, stock con semáforo y botón `+ Stock`.
- **Detalle del producto sin perder contexto:** Al hacer clic en una fila/tarjeta, abrir un **panel lateral derecho (*drawer*)** o modal centrado limpio con la ficha del producto y sus acciones (*+ Sumar stock*, *Ajuste manual*, *Editar*, *Ver historial*).

---

## 6. Plan de Entregas para Claude (Móvil + PC juntos en cada entrega)

Cada entrega debe compilar CSS (`npm run css`), pasar `mvn test` y actualizar `CHANGELOG.md` antes de pasar a la siguiente:

- [x] **Entrega 1 — Navegación y base visual:** Barra inferior móvil (5 pestañas con `Vender` al centro) + vista `Más` + sidebar PC con botón destacado `+ Nueva venta` + vocabulario actualizado + placeholders de foto en `fotos.js` + ruta `#/vender`.
- [x] **Entrega 2 — Pantalla `Vender` (Móvil 2 pasos + PC pantalla dividida):** Catálogo visual con pastillas de categorías, cuadrícula/lista, toque `+1`, barra flotante móvil / panel fijo de canasta en PC, confirmación con cliente, pantalla de éxito con WhatsApp y soporte de pre-carga por URL.
- [x] **Entrega 3 — Pantalla `Inventario` + `stockInicial`:** Contadores tocables, pastillas de categoría, tarjetas/tabla limpias con `+ Stock`, ficha de producto (modal móvil / drawer o modal PC), modo `+ Recibir stock` visual y soporte backend/frontend de `stockInicial` con tests.
- [x] **Entrega 4 — Pantalla `Inicio` renovada:** Accesos rápidos (`+ Nueva venta`, `+ Recibir stock`), tarjetas de pulso (`Ventas hoy`, `Stock bajo`), layout en 2 columnas en PC para `Clientes por contactar`, botón directo **`Venderle`** precargando cliente y producto en `#/vender`, confirmación previa al vender y exclusión de ajustes manuales del resumen.
- [x] **Entrega 5 — Estado activo visible en navegación (Opción A «Pastilla suave», Móvil + PC):** Corregir el conflicto de capas de Tailwind v4 (`@layer utilities` de `text-tenue` sobre `@layer components` de `[aria-current="page"]`), envolver los iconos de `#nav-inferior` en la cápsula suave `.nav-tab-icono` (fondo suave `--s-acento`, ícono y texto en `--s-acento` + negrita + trazo `2.3`), añadir aro activo `--s-acento` al botón central `Vender` (y al CTA del sidebar en PC), corregir el color activo del menú lateral PC, actualizar versión de caché en `sw.js`, compilar CSS (`npm run css`), verificar `mvn test` y anotar el cambio en `CHANGELOG.md`.
- [x] **Entrega 6 — Iconos placeholder duotono para productos (`fotos.js` + `app.css`):** Reemplazar los trazos actuales por los 10 diseños SVG duotono exactos definidos en [`docs/ICONOS-PRODUCTOS-HANDOFF.md`](./ICONOS-PRODUCTOS-HANDOFF.md) (caja neutra limpia `.prod-icono-caja`, contorno pizarra `.prod-trazo`, relleno suave por categoría `.prod-relleno`, etiqueta blanca `.prod-etiqueta` y hueco de asa `.prod-hueco` vía clases CSS — sin `fill="var(...)"` en atributos XML), actualizar el mapeo `DIBUJOS` al catálogo real de SAM, compilar CSS (`npm run css`), subir `VERSION` en `sw.js`, pasar `mvn test` y anotar el cambio en `CHANGELOG.md`.

---

## 7. Ideas visuales futuras (To-Do sin prioridad — no oficial)

> Ideas de arte / pulido visual para explorar después con calma. No bloquean la salida a producción.

- [ ] **Arte / celebración estilo Glovo en la pantalla `"¡Venta registrada!"` (`vender.js`):** Mostrar el arte optimizado [`/img/venta-lista.jpg`](../src/main/resources/static/img/venta-lista.jpg) (360×360 Retina, ~22 KB, fondo blanco limpio) con micro-animación CSS suave de entrada (escala + pequeño rebote respetando `prefers-reduced-motion`) encima del título `¡Venta registrada!`. Referencia visual aprobada: [`docs/sam_venta_registrada_arte.jpg`](./sam_venta_registrada_arte.jpg).
