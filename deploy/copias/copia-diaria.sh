#!/usr/bin/env bash
# SAM: daily copy of the production database, on the Google Cloud VM.
#
# Run every day at 11:00 p.m. Honduras time by sam-copia.timer (installed by instalar-en-vm.sh).
#  1. pg_dump of sam_db from the "db" container, compressed (custom format, -Fc).
#  2. Checks the file can be read back (pg_restore --list), then keeps it as sam-AAAA-MM-DD.dump.
#  3. Keeps only the newest 7 copies on the VM: the homelab keeps the long history.
#  4. Telegram alert if the copy failed, or if the homelab has not downloaded a copy for 3 days.
set -euo pipefail

CARPETA="${SAM_COPIAS_CARPETA:-/var/backups/sam}"
ESTADO="${SAM_COPIAS_ESTADO:-/var/lib/sam-copias}"
CONFIG="${SAM_COPIAS_CONFIG:-/etc/sam-copias.env}"
PROYECTO="${SAM_COPIAS_PROYECTO:-sam}"   # Docker Compose project name (docker-compose.prod.yml: name: sam)
GUARDAR=7
DIAS_SIN_DESCARGA=3

# Telegram token and chat id (root-only file). Without it the copy still runs, without alerts.
TELEGRAM_TOKEN=""; TELEGRAM_CHAT_ID=""
[ -r "$CONFIG" ] && . "$CONFIG"

avisar() {
    echo "AVISO: $1" >&2
    if [ -n "$TELEGRAM_TOKEN" ] && [ -n "$TELEGRAM_CHAT_ID" ]; then
        curl -s -o /dev/null --max-time 20 \
            --data-urlencode "chat_id=$TELEGRAM_CHAT_ID" --data-urlencode "text=SAM copias: $1" \
            "https://api.telegram.org/bot$TELEGRAM_TOKEN/sendMessage" || echo "No se pudo enviar el aviso por Telegram" >&2
    fi
}

# Note: "set -e" does not apply inside a function called from "if", so every step checks itself.
hacer_copia() {
    local contenedor hoy destino temporal
    contenedor=$(docker ps -q --filter "label=com.docker.compose.project=$PROYECTO" \
                              --filter "label=com.docker.compose.service=db") || return 1
    [ -n "$contenedor" ] || { echo "El contenedor de la base de datos no está en marcha" >&2; return 1; }

    hoy=$(TZ=America/Tegucigalpa date +%F)
    destino="$CARPETA/sam-$hoy.dump"
    temporal="$CARPETA/.sam-$hoy.dump.parcial"

    docker exec "$contenedor" pg_dump -U sam_admin -d sam_db -Fc > "$temporal" || return 1
    # A copy that cannot be read back is worse than none: it gives false confidence.
    docker exec -i "$contenedor" pg_restore --list > /dev/null < "$temporal" || return 1
    chmod 640 "$temporal" && mv -f "$temporal" "$destino" || return 1
    echo "Copia guardada: $destino ($(du -h "$destino" | cut -f1))"

    # Keep the newest $GUARDAR copies (names sort by date).
    ls -1 "$CARPETA"/sam-*.dump | sort -r | tail -n +$((GUARDAR + 1)) | xargs -r rm -f --
}

fallo=0
if ! hacer_copia; then
    fallo=1
    rm -f "$CARPETA"/.sam-*.dump.parcial
    avisar "la copia diaria de la base de datos FALLÓ en la VM. Mira: sudo journalctl -u sam-copia"
fi

# The homelab records each successful download by touching this file (see sam-copias-ssh).
ultimo=$(stat -c %Y "$ESTADO/ultimo-recibido" 2>/dev/null || echo 0)
dias=$(( ($(date +%s) - ultimo) / 86400 ))
if [ "$dias" -ge "$DIAS_SIN_DESCARGA" ]; then
    avisar "el homelab lleva $dias días sin descargar copias de la VM. ¿Está apagado o sin internet?"
fi
# A failed copy shows as "failed" in systemctl status sam-copia.
exit "$fallo"
