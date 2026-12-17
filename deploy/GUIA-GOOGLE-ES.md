# Guía: poner SAM en Google Cloud **sin pagar nada**

Esta guía lleva SAM desde cero hasta `https://sam.samuelriedel.com`, usando la VM
**`e2-micro` gratis** de Google Cloud ("Free Tier") y el dominio que ya tienes.

> ⚠️ Google cambia sus pantallas y condiciones de vez en cuando. Antes de aceptar algo,
> compara con la página oficial del plan gratis:
> <https://docs.cloud.google.com/free/docs/free-cloud-features>

---

## 0. Reglas de oro para no pagar nunca

Lo que es gratis **cada mes, sin fecha de fin** (si no te pasas de esto, no se cobra nada):

| Recurso | Límite gratis | Qué usamos |
| :--- | :--- | :--- |
| VM `e2-micro` (2 vCPU compartidas, 1 GB RAM) | 1 VM todo el mes, **solo** en `us-east1`, `us-central1` o `us-west1` | 1 VM en `us-east1` (Carolina del Sur, la más cerca de Honduras) |
| Disco | 30 GB de disco **"Standard persistent disk"** | 30 GB *standard* |
| Tráfico de salida | 1 GB al mes desde Norteamérica | muy poco (una sola persona usando SAM) |
| Certificado HTTPS | Let's Encrypt (lo pide Caddy) | gratis |
| Dominio | `sam.samuelriedel.com` | ya lo pagas en Namecheap |

1. **Región**: solo `us-east1`, `us-central1` o `us-west1`. En cualquier otra región, la VM se cobra.
2. **Tipo de máquina**: solo `e2-micro`. Una `e2-small` o mayor se cobra.
3. **Disco**: tipo **Standard** ("Standard persistent disk"), **30 GB como máximo**.
   El que Google propone por defecto ("Balanced") **se cobra**: hay que cambiarlo.
4. **Sin copias automáticas de Google** (snapshots / "Backup") ni "Ops Agent":
   cuestan dinero o memoria. Las copias de SAM las hacemos nosotros (tarea 6.3).
5. **Una sola VM.** Lo gratis son las horas de un mes de *una* `e2-micro`; dos VMs encendidas = se paga la mitad.
6. **Alarma de presupuesto** (paso 2): si algo empezara a costar, te llega un correo.

> **La IP pública**: Google cobra las IPv4 públicas desde 2024 y su página del plan gratis
> no dice si la de la `e2-micro` va incluida. Después de 2–3 días, mira
> **Facturación → Informes**: si aparece un coste de "External IP", avísame. La
> alternativa sin IP pública es un túnel de Cloudflare (lo montaríamos juntos).

---

## 1. Crear la cuenta de Google Cloud

1. Entra en <https://console.cloud.google.com/> con tu cuenta de Google.
2. Acepta las condiciones y pulsa **Activar / Start free** (prueba gratis).
3. País: **España**. Tipo de cuenta: **Individual**. Pon tu tarjeta.
   - Durante la **prueba (90 días, 300 $ de crédito)** no se cobra nada.
   - ⚠️ Cuando acaba la prueba, Google **para la VM** si no activas la cuenta completa.
     Antes del día 90 te llegará un aviso: pulsa **Activar cuenta completa / Activate full account**.
     La VM sigue siendo gratis mientras respetes las reglas del paso 0; solo lo que pase
     de esos límites se cobraría (por eso la alarma del paso 2).
4. Crea un proyecto: arriba, selector de proyectos → **Nuevo proyecto** → nombre `sam`.
   Asegúrate de que está seleccionado arriba antes de seguir.

## 2. Alarma de presupuesto (protección)

1. Menú ☰ → **Facturación** (Billing) → **Presupuestos y alertas** (Budgets & alerts) → **Crear presupuesto**.
2. Nombre `alerta-1-euro`, todos los proyectos y servicios.
3. Importe: **1** (en tu moneda). Umbrales: **50 %** y **100 %** de gasto *real*.
4. Avisos por correo a los administradores de facturación (tú). Guardar.

Si alguna vez llega ese correo, avísame antes de tocar nada.

## 3. Crear la llave SSH (en TU PC)

En **PowerShell de tu PC** (no en la app de Claude ni en el homelab):

```text
ssh-keygen -t ed25519 -f $HOME\.ssh\google_sam -C samuel
```

Pulsa Enter para dejarla sin frase, o pon una que recuerdes. Se crean dos archivos:
`google_sam` (privada, **no la compartas nunca**) y `google_sam.pub` (pública, la que
se le da a Google). El final de la llave (`-C samuel`) es importante: **Google crea en la
VM un usuario con ese nombre** (`samuel`). Para ver la pública:

```text
Get-Content $HOME\.ssh\google_sam.pub
```

## 4. Crear la VM

1. Menú ☰ → **Compute Engine** → **Instancias de VM** (VM instances).
   La primera vez pide **habilitar la API de Compute Engine**: acepta y espera 1-2 minutos.
2. **Crear instancia** (Create instance).
3. **Nombre**: `sam-prod`.
4. **Región**: `us-east1 (South Carolina)`. Zona: cualquiera (p. ej. `us-east1-b`).
5. **Máquina**: serie **E2** → tipo **`e2-micro`**.
6. **SO y almacenamiento** (Boot disk) → **Cambiar**:
   - Sistema operativo: **Ubuntu**. Versión: **Ubuntu 24.04 LTS (x86/64)** (no la "Minimal" ni la "Arm64").
   - Tipo de disco: **Disco persistente estándar** (Standard persistent disk). ⚠️ no "Balanced" ni "SSD".
   - Tamaño: **30 GB**.
   - Seleccionar.
7. **Protección de datos / Backup** (si aparece): **sin copias de seguridad** (No backups).
8. **Redes** (Networking):
   - Firewall: marca **Permitir tráfico HTTP** y **Permitir tráfico HTTPS**
     (abre los puertos 80 y 443; el 22 de SSH ya viene abierto).
   - Interfaz de red → IPv4 externa: **Efímera** (Ephemeral), la que viene por defecto.
9. **Observabilidad** (si aparece): desmarca **Instalar Ops Agent**.
10. **Seguridad** → **Administrar acceso** → **Claves SSH** → **Agregar elemento**:
    pega el contenido entero de `google_sam.pub`.
11. **Crear**. En 1-2 minutos estará en verde. Apunta la **IP externa**.

> El precio estimado que muestra Google a la derecha **puede no descontar** el plan
> gratis. Lo fiable es: región, tipo y disco del paso 0 correctos + la alarma del paso 2.

## 5. Apuntar `sam.samuelriedel.com` a la VM (Namecheap)

Tu web en `www.samuelriedel.com` (GitHub Pages) **no se toca**: solo añadimos un nombre nuevo.

1. Namecheap → **Domain List** → `samuelriedel.com` → **Manage** → **Advanced DNS**.
2. **Add New Record**:
   - Type: **A Record**
   - Host: **sam**
   - Value: la **IP externa** de la VM
   - TTL: Automatic
3. Guardar (✓). Para comprobarlo (desde el homelab o cualquier terminal):
   `dig +short sam.samuelriedel.com` debe devolver la IP de la VM. Puede tardar de
   unos minutos a una hora.

> La IP **efímera** se mantiene mientras la VM existe y no la detienes. Si algún día
> paras la VM (Detener / Stop) y la vuelves a encender, puede cambiar: entonces
> actualiza este registro A con la IP nueva.

## 6. Entrar en la VM

En **PowerShell de tu PC**:

```text
ssh -i $HOME\.ssh\google_sam samuel@IP_DE_LA_VM
```

La primera vez pregunta si confías en el servidor: escribe `yes`.

## 7. Preparar la VM y descargar SAM

Ya dentro de la VM:

```bash
git clone https://github.com/Samuel-Riedel/sam-erp.git
cd sam-erp
bash deploy/preparar-vm.sh
exit
```

El script actualiza Ubuntu, instala Docker, crea **2 GB de swap** (memoria de reserva en
el disco, imprescindible con 1 GB de RAM) y limita el tamaño de los logs.

> Si el repositorio es **privado**, `git clone` pedirá credenciales. Lo más seguro es una
> *deploy key* de solo lectura: en la VM `ssh-keygen -t ed25519 -f ~/.ssh/github_sam -N ""`,
> pega `~/.ssh/github_sam.pub` en GitHub → repo → **Settings → Deploy keys** (sin permiso de
> escritura) y clona con
> `GIT_SSH_COMMAND="ssh -i ~/.ssh/github_sam" git clone git@github.com:Samuel-Riedel/sam-erp.git`.

El `exit` es necesario: al volver a entrar, tu usuario ya puede usar `docker`.

## 8. Secretos de producción y arranque

Vuelve a entrar (paso 6) y:

```bash
cd sam-erp
cp .env.prod.example .env.prod
chmod 600 .env.prod
openssl rand -base64 48 | tr -d "\n/+="; echo    # ejecútalo 2 veces: una para POSTGRES_PASSWORD y otra para DB_PASSWORD
openssl rand -base64 64 | tr -d "\n"; echo       # para JWT_SECRET
openssl rand -base64 24 | tr -d "\n/+="; echo    # para SAM_PRIMERA_CUENTA_PASSWORD (tu cuenta)
nano .env.prod                                   # pega cada valor; Ctrl+O, Enter, Ctrl+X para guardar y salir
```

En `.env.prod` pon también tu cuenta (`SAM_PRIMERA_CUENTA_USERNAME`, `_NOMBRE` y `_PASSWORD`):
es la **primera cuenta SUPER_USER**, que la app crea sola al arrancar por primera vez,
cuando la base de datos aún no tiene ninguna cuenta. Después puedes cambiar la
contraseña desde la propia app (menú → **Cambiar contraseña**).
Si dejas `change-me`, la app no arranca (es demasiado corta).

Guarda también una copia de `.env.prod` en tu gestor de contraseñas: sin
`POSTGRES_PASSWORD` / `DB_PASSWORD` no se puede entrar a la base de datos.

Arranca todo. ⏳ **La primera vez tarda bastante (10-20 minutos)**: la VM es pequeña y
compila la app usando la swap. Es normal que parezca parada un rato.

```bash
docker compose -f docker-compose.prod.yml --env-file .env.prod up -d --build
docker compose -f docker-compose.prod.yml --env-file .env.prod ps
docker compose -f docker-compose.prod.yml --env-file .env.prod logs -f caddy
```

En los logs de Caddy debe aparecer `certificate obtained successfully`. `Ctrl+C` para
dejar de mirar los logs (no para nada).

## 9. Comprobar

Abre <https://sam.samuelriedel.com> en el navegador: candado cerrado y pantalla de SAM.
En el móvil (Chrome) ya aparece **"Instalar app"**.

Entra con tu cuenta (la de `SAM_PRIMERA_CUENTA_*`). En los logs de la app
(`sam logs app`) debe aparecer `Creada la primera cuenta SUPER_USER`.

Después, **borra las tres líneas `SAM_PRIMERA_CUENTA_*` de `.env.prod`** (`nano .env.prod`)
y reinicia la app (`sam up -d app`): ya no hacen falta, y así la contraseña no queda en
un archivo del servidor. Desde tu cuenta creas la de tu hermano (ADMIN).

## 10. Copias de seguridad diarias al homelab

La VM hace una copia de la base de datos cada noche (11:00 p. m. de Honduras) y guarda las 7 últimas.
El homelab se las descarga cada hora a su disco secundario (`/mnt/hdd2/sam-backups`) y guarda
30 diarias más una por mes durante un año. Si el homelab pasa 3 días sin descargar, la VM avisa por
Telegram (@wolfie_monitor_bot). Todo el detalle está en el manual `sam-copias-ES.md` del homelab.

1. **En el homelab**, crea la carpeta del disco secundario (pide tu contraseña de `sudo`):
   ```bash
   sudo mkdir /mnt/hdd2/sam-backups && sudo chown samuel_riedel: /mnt/hdd2/sam-backups
   ```
2. **En el homelab**, copia la llave pública de las copias (una línea que empieza por `ssh-ed25519`).
   Es pública: no pasa nada si alguien la ve.
   ```bash
   cat ~/.ssh/sam_copias.pub
   ```
3. **En la VM**, instala las copias pegando esa línea entre comillas:
   ```bash
   cd ~/sam-erp && git pull && sudo deploy/copias/instalar-en-vm.sh "ssh-ed25519 AAAA... sam-copias@homelab"
   ```
   Te pedirá el `TELEGRAM_TOKEN` y el `TELEGRAM_CHAT_ID`: cópialos del archivo
   `~/web-visits-notifier/.env` del homelab (el token no se ve al pegarlo). Al terminar llega un
   mensaje de prueba a Telegram y se hace la primera copia.
4. **En el homelab**, descarga ya la primera copia, sin esperar a la hora en punto:
   ```bash
   ~/sam-copias/descargar-copias.sh && ls -lh /mnt/hdd2/sam-backups/diarias/
   ```

---

## Cheat sheet (en la VM, dentro de `~/sam-erp`)

Para abreviar: `alias sam='docker compose -f docker-compose.prod.yml --env-file .env.prod'`
(añádelo al final de `~/.bashrc` para que dure).

| Comando | Qué hace |
| :--- | :--- |
| `sam ps` | Muestra los 3 contenedores (db, app, caddy) y si están sanos. |
| `sam logs -f app` | Sigue los mensajes de la app en directo (Ctrl+C para salir). |
| `sam restart app` | Reinicia solo la app (por ejemplo, tras cambiar `.env.prod`). |
| `git pull && sam up -d --build` | Actualiza a la última versión del código y la vuelve a arrancar (tarda varios minutos en esta VM). |
| `sam down` | Para todo **sin borrar datos** (los volúmenes se quedan). |
| `sam exec db psql -U sam_user -d sam_db` | Abre la consola SQL de la base de datos. |
| `free -h` | Muestra cuánta memoria (RAM y swap) se está usando. |
| `docker stats --no-stream` | Muestra cuánta memoria y CPU usa cada contenedor. |
| `df -h /` | Muestra cuánto disco queda libre (son 30 GB). |
| `sudo ls -lh /var/backups/sam/` | Muestra las 7 copias diarias de la base de datos que guarda la VM. |
| `sudo systemctl start sam-copia.service` | Hace una copia de la base de datos ahora (sin esperar a la noche). |
| `sudo journalctl -u sam-copia -n 30` | Muestra cómo fueron las últimas copias y, si alguna falló, por qué. |

⚠️ **Nunca** `sam down -v`: la `-v` borra los volúmenes, es decir, **toda la base de datos**
y los certificados.

## Problemas comunes

| Síntoma | Causa probable y solución |
| :--- | :--- |
| La web no abre (tiempo de espera) | Faltó marcar **HTTP/HTTPS** al crear la VM: en la VM → **Editar** → Firewall → marca los dos → Guardar. |
| Caddy no consigue el certificado | El DNS aún no apunta a la IP (`dig +short sam.samuelriedel.com`) o el puerto 80 está cerrado. Caddy reintenta solo. |
| La compilación se corta con `killed` o `exit code 137` | Falta memoria: comprueba que hay swap (`free -h`, debe salir `Swap: 2.0Gi`). Si no, vuelve a ejecutar `bash deploy/preparar-vm.sh`. |
| SAM va muy lento | `free -h`: si la swap está muy usada, `sam restart app`. Es una VM pequeña; para una persona es suficiente. |
| `permission denied` al usar docker | No saliste y volviste a entrar tras el paso 7. |
| La app se reinicia sin parar | `sam logs app`: casi siempre es un valor mal copiado en `.env.prod` (p. ej. `SAM_PRIMERA_CUENTA_PASSWORD` de menos de 12 caracteres). |
| La web dejó de abrir después de parar/encender la VM | La IP efímera cambió: pon la nueva en Namecheap (paso 5). |
| Llega el correo de la alarma de presupuesto | Mira **Facturación → Informes** qué está costando y avísame antes de tocar nada. |

## Historial

- 2026-12-13: guía creada para Oracle Cloud (tarea 6.2). Stack: PostgreSQL 16 + app + Caddy (HTTPS automático).
- 2026-12-14: primera cuenta SUPER_USER desde `.env.prod`.
- 2026-12-16: Oracle no daba VM ("Out of host capacity"); se cambia a **Google Cloud `e2-micro`**.
  Memoria ajustada para 1 GB (Java 256 MB, PostgreSQL pequeño), límite de logs de Docker.
- 2026-12-17: copias diarias al homelab (tarea 6.3, paso 10).
