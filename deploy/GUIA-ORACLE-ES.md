# Guía: poner SAM en Oracle Cloud **sin pagar nada**

Esta guía lleva SAM desde cero hasta `https://sam.samuelriedel.com`, usando solo lo
**gratis para siempre** ("Always Free") de Oracle Cloud y el dominio que ya tienes.

> ⚠️ Oracle cambia sus pantallas y condiciones de vez en cuando. Antes de aceptar algo,
> compara con la página oficial: <https://www.oracle.com/cloud/free/> y la lista de
> recursos gratis: <https://docs.oracle.com/en-us/iaas/Content/FreeTier/freetier_topics-Always_Free_Resources.htm>

---

## 0. Reglas de oro para no pagar nunca

1. **No pulses nunca "Upgrade to Pay As You Go" / "Upgrade your account".**
   Mientras no lo hagas, la cuenta es de nivel gratuito: cuando se acaban los 30 días
   de prueba, Oracle **no cobra**: simplemente apaga lo que no sea "Always Free".
2. **Crea solo cosas con la etiqueta "Always Free-eligible"** (aparece al elegir la
   imagen y la forma de la VM). Si algo no la tiene, no lo crees.
3. **No crees "Reserved Public IP", balanceadores de carga ni bases de datos de pago.**
   SAM no los necesita: lleva su propia base de datos dentro de la VM.
4. **La tarjeta solo es para verificar que eres una persona.** Oracle puede hacer una
   retención pequeña y temporal (se devuelve sola). Las tarjetas prepago o virtuales
   a veces se rechazan; usa una de débito o crédito normal.
5. **Pon una alarma de presupuesto** (paso 2): si algún día algo empezara a costar,
   te llega un correo.

Lo que usaremos (todo gratis):

| Recurso | Qué usamos | Límite gratis |
| :--- | :--- | :--- |
| VM Ampere (ARM) `VM.Standard.A1.Flex` | 1 OCPU, 6 GB RAM | hasta 4 OCPU y 24 GB en total |
| Disco de arranque | ~50 GB | hasta 200 GB en total |
| IP pública | la que da la VM al crearse | incluida |
| Tráfico de salida | muy poco | 10 TB al mes |
| Certificado HTTPS | Let's Encrypt (lo pide Caddy) | gratis |
| Dominio | `sam.samuelriedel.com` | ya lo pagas en Namecheap |

---

## 1. Crear la cuenta de Oracle Cloud

1. Entra en <https://signup.cloud.oracle.com/>.
2. País: **España** (donde está tu tarjeta y tu dirección). Nombre y correo reales.
3. Verifica el correo y elige una contraseña (guárdala en tu gestor de contraseñas).
4. **Home Region (región de origen)**: ⚠️ **no se puede cambiar después**, y la VM
   gratis solo se puede crear en esa región. Recomendado, por cercanía a Honduras:
   **Mexico Central (Querétaro)**. Alternativa: **US East (Ashburn)**.
5. Datos de dirección y la tarjeta (solo verificación, ver regla 4).
6. Espera el correo "Your account is ready" (de minutos a unas horas).

## 2. Alarma de presupuesto (protección)

1. Menú ☰ → **Billing & Cost Management** → **Budgets** → **Create Budget**.
2. Nombre `alerta-1-dolar`, cantidad mensual **1** (USD), alerta al **1 %** de gasto
   real, con tu correo.
3. Guardar. Si alguna vez llega ese correo, avísame antes de tocar nada.

## 3. Crear la llave SSH (en TU PC)

En **PowerShell de tu PC** (no en la app de Claude ni en el homelab):

```text
ssh-keygen -t ed25519 -f $HOME\.ssh\oracle_sam -C "oracle-sam"
```

Pulsa Enter para dejarla sin frase, o pon una que recuerdes. Se crean dos archivos:
`oracle_sam` (privada, **no la compartas nunca**) y `oracle_sam.pub` (pública, la que
se le da a Oracle). Para ver la pública:

```text
Get-Content $HOME\.ssh\oracle_sam.pub
```

## 4. Crear la VM

1. Menú ☰ → **Compute** → **Instances** → **Create instance**.
2. **Name**: `sam-prod`.
3. **Image and shape** → **Edit**:
   - **Image**: *Canonical Ubuntu* **24.04** (no la "Minimal").
   - **Shape**: **Ampere** → `VM.Standard.A1.Flex` → **1 OCPU** y **6 GB** de memoria.
     Debe verse la etiqueta **Always Free-eligible**.
4. **Networking**: deja que cree una red nueva (VCN) y marca
   **Assign a public IPv4 address**.
5. **Add SSH keys** → **Paste public keys** → pega el contenido de `oracle_sam.pub`.
6. **Boot volume**: deja el tamaño por defecto.
7. **Create**. En 1-2 minutos estará *Running*. Apunta la **Public IP address**.

**Si sale "Out of capacity"** (pasa a menudo con Ampere): prueba otro
*Availability Domain* si hay, o vuelve a intentarlo más tarde (a otra hora o al día
siguiente). No elijas otra forma que no sea "Always Free-eligible".

> **¿Por qué 1 OCPU y 6 GB y no los 24 GB gratis?** SAM va sobrado con eso, y Oracle
> puede recuperar VMs gratuitas que pasan 7 días casi sin usar CPU, red **y** memoria
> (menos del 20 %). Con 6 GB, Java + PostgreSQL ocupan más del 20 % de la memoria, así
> que la VM no cuenta como "inactiva". Aun así, las copias de seguridad diarias
> (tarea 6.3) son la red de seguridad de los datos.

## 5. Abrir los puertos 80 y 443 en Oracle

Oracle tiene **dos** cortafuegos: el de la nube (este paso) y el de la propia VM
(lo abre el script del paso 8).

1. En la página de la instancia → **Primary VNIC** → enlace de la **Subnet**.
2. **Security Lists** → la que se llama *Default Security List…* → **Add Ingress Rules**.
3. Añade dos reglas (Source CIDR `0.0.0.0/0`, IP Protocol **TCP**):
   - Destination Port Range: **80**
   - Destination Port Range: **443**
4. Guardar. (El puerto 22 de SSH ya viene abierto.)

## 6. Apuntar `sam.samuelriedel.com` a la VM (Namecheap)

Tu web en `www.samuelriedel.com` (GitHub Pages) **no se toca**: solo añadimos un nombre nuevo.

1. Namecheap → **Domain List** → `samuelriedel.com` → **Manage** → **Advanced DNS**.
2. **Add New Record**:
   - Type: **A Record**
   - Host: **sam**
   - Value: la **IP pública** de la VM
   - TTL: Automatic
3. Guardar (✓). Para comprobarlo (desde el homelab o cualquier terminal):
   `dig +short sam.samuelriedel.com` debe devolver la IP de la VM. Puede tardar de
   unos minutos a una hora.

## 7. Entrar en la VM

En **PowerShell de tu PC**:

```text
ssh -i $HOME\.ssh\oracle_sam ubuntu@IP_DE_LA_VM
```

La primera vez pregunta si confías en el servidor: escribe `yes`.

## 8. Preparar la VM y descargar SAM

Ya dentro de la VM:

```bash
git clone https://github.com/Samuel-Riedel/sam-erp.git
cd sam-erp
bash deploy/preparar-vm.sh
exit
```

> Si el repositorio es **privado**, `git clone` pedirá credenciales. Lo más seguro es una
> *deploy key* de solo lectura: en la VM `ssh-keygen -t ed25519 -f ~/.ssh/github_sam -N ""`,
> pega `~/.ssh/github_sam.pub` en GitHub → repo → **Settings → Deploy keys** (sin permiso de
> escritura) y clona con
> `GIT_SSH_COMMAND="ssh -i ~/.ssh/github_sam" git clone git@github.com:Samuel-Riedel/sam-erp.git`.

El `exit` es necesario: al volver a entrar, tu usuario ya puede usar `docker`.

## 9. Secretos de producción y arranque

Vuelve a entrar (paso 7) y:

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
cuando la base de datos aún no tiene ninguna cuenta. Guarda esa contraseña en tu gestor:
la app todavía no permite cambiarla. Si dejas `change-me`, la app no arranca (es demasiado corta).

Guarda también una copia de `.env.prod` en tu gestor de contraseñas: sin
`POSTGRES_PASSWORD` / `DB_PASSWORD` no se puede entrar a la base de datos.

Arranca todo (la primera vez tarda unos minutos, compila la app):

```bash
docker compose -f docker-compose.prod.yml --env-file .env.prod up -d --build
docker compose -f docker-compose.prod.yml --env-file .env.prod ps
docker compose -f docker-compose.prod.yml --env-file .env.prod logs -f caddy
```

En los logs de Caddy debe aparecer `certificate obtained successfully`. `Ctrl+C` para
dejar de mirar los logs (no para nada).

## 10. Comprobar

Abre <https://sam.samuelriedel.com> en el navegador: candado cerrado y pantalla de SAM.
En el móvil (Chrome) ya aparece **"Instalar app"**.

Entra con tu cuenta (la de `SAM_PRIMERA_CUENTA_*`). En los logs de la app
(`sam logs app`) debe aparecer `Creada la primera cuenta SUPER_USER`.

Después, **borra las tres líneas `SAM_PRIMERA_CUENTA_*` de `.env.prod`** (`nano .env.prod`)
y reinicia la app (`sam up -d app`): ya no hacen falta, y así la contraseña no queda en
un archivo del servidor. Desde tu cuenta creas las de tu hermano (ADMIN) y la familia (USER).

---

## Cheat sheet (en la VM, dentro de `~/sam-erp`)

Para abreviar: `alias sam='docker compose -f docker-compose.prod.yml --env-file .env.prod'`
(añádelo al final de `~/.bashrc` para que dure).

| Comando | Qué hace |
| :--- | :--- |
| `sam ps` | Muestra los 3 contenedores (db, app, caddy) y si están sanos. |
| `sam logs -f app` | Sigue los mensajes de la app en directo (Ctrl+C para salir). |
| `sam restart app` | Reinicia solo la app (por ejemplo, tras cambiar `.env.prod`). |
| `git pull && sam up -d --build` | Actualiza a la última versión del código y la vuelve a arrancar. |
| `sam down` | Para todo **sin borrar datos** (los volúmenes se quedan). |
| `sam exec db psql -U sam_user -d sam_db` | Abre la consola SQL de la base de datos. |

⚠️ **Nunca** `sam down -v`: la `-v` borra los volúmenes, es decir, **toda la base de datos**
y los certificados.

## Problemas comunes

| Síntoma | Causa probable y solución |
| :--- | :--- |
| "Out of capacity" al crear la VM | Oracle no tiene Ampere libre ahora. Reintentar más tarde u otro Availability Domain. |
| La web no abre (tiempo de espera) | Falta el paso 5 (Security List) o el script del paso 8 (firewall de la VM). |
| Caddy no consigue el certificado | El DNS aún no apunta a la IP (`dig +short sam.samuelriedel.com`) o el puerto 80 está cerrado. Caddy reintenta solo. |
| `permission denied` al usar docker | No saliste y volviste a entrar tras el paso 8. |
| La app se reinicia sin parar | `sam logs app`: casi siempre es un valor mal copiado en `.env.prod` (p. ej. `SAM_PRIMERA_CUENTA_PASSWORD` de menos de 12 caracteres). |

## Historial

- 2026-12-13: guía creada (tarea 6.2). Stack: PostgreSQL 16 + app + Caddy (HTTPS automático).
- 2026-12-14: primera cuenta SUPER_USER desde `.env.prod` (pasos 9 y 10).
