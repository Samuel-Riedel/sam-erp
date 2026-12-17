#!/usr/bin/env bash
# SAM: installs the daily database copy on the Google Cloud VM. Run it ON THE VM, from the repo:
#
#   cd ~/sam-erp && sudo deploy/copias/instalar-en-vm.sh "ssh-ed25519 AAAA... sam-copias@homelab"
#
# The argument is the homelab's PUBLIC key for backups (~/.ssh/sam_copias.pub on the homelab).
# It can be run again safely: it updates the scripts and keeps the Telegram settings.
set -euo pipefail

[ "$(id -u)" -eq 0 ] || { echo "Ejecútalo con sudo."; exit 1; }
LLAVE="${1:-}"
case "$LLAVE" in
    ssh-ed25519\ *) ;;
    *) echo "Falta la llave pública del homelab (empieza por ssh-ed25519). Mira la guía."; exit 1 ;;
esac
AQUI="$(cd "$(dirname "$0")" && pwd)"

echo "==> 1/5 rsync (para que el homelab descargue las copias)"
[ -x /usr/bin/rrsync ] || { apt-get update -qq && apt-get install -y -qq rsync; }
[ -x /usr/bin/rrsync ] || { echo "No encuentro /usr/bin/rrsync después de instalar rsync."; exit 1; }

echo "==> 2/5 Usuario 'samcopias': solo puede leer las copias, nada más"
id samcopias > /dev/null 2>&1 || useradd --system --create-home --home-dir /var/lib/sam-copias --shell /bin/sh samcopias
# "*" = no password login possible, but not "locked" (a locked account cannot use SSH keys either).
usermod -p '*' samcopias
install -d -m 755 -o samcopias -g samcopias /var/lib/sam-copias
# 2750: the "2" (setgid) makes every new copy inherit the samcopias group, so samcopias can read it
# (the copy is written by root; without it the file's group would be root and the download fails).
install -d -m 2750 -o root -g samcopias /var/backups/sam
chmod 2750 /var/backups/sam
find /var/backups/sam -maxdepth 1 -name 'sam-*.dump' -exec chgrp samcopias {} +
install -d -m 700 -o samcopias -g samcopias /var/lib/sam-copias/.ssh
# restrict: no shell, no port forwarding; command=: whatever the key asks, only sam-copias-ssh runs.
echo "restrict,command=\"/usr/local/bin/sam-copias-ssh\" $LLAVE" > /var/lib/sam-copias/.ssh/authorized_keys
chown samcopias:samcopias /var/lib/sam-copias/.ssh/authorized_keys
chmod 600 /var/lib/sam-copias/.ssh/authorized_keys
# The 3-day alert starts counting from today.
[ -e /var/lib/sam-copias/ultimo-recibido ] || install -m 644 -o samcopias -g samcopias /dev/null /var/lib/sam-copias/ultimo-recibido

echo "==> 3/5 Scripts y temporizador"
install -m 755 "$AQUI/copia-diaria.sh" /usr/local/bin/sam-copia-diaria
install -m 755 "$AQUI/sam-copias-ssh" /usr/local/bin/sam-copias-ssh
install -m 644 "$AQUI/sam-copia.service" "$AQUI/sam-copia.timer" /etc/systemd/system/
systemctl daemon-reload
systemctl enable --now sam-copia.timer

echo "==> 4/5 Avisos por Telegram (@wolfie_monitor_bot)"
if [ -s /etc/sam-copias.env ]; then
    echo "Ya configurados en /etc/sam-copias.env (no se cambian)."
else
    echo "Copia los valores de ~/web-visits-notifier/.env del homelab. No se muestran al escribir."
    read -rsp "TELEGRAM_TOKEN: " token; echo
    read -rp "TELEGRAM_CHAT_ID: " chat
    umask 077
    printf 'TELEGRAM_TOKEN=%q\nTELEGRAM_CHAT_ID=%q\n' "$token" "$chat" > /etc/sam-copias.env
    . /etc/sam-copias.env
    codigo=$(curl -s -o /dev/null -w '%{http_code}' --max-time 20 --data-urlencode "chat_id=$TELEGRAM_CHAT_ID" \
        --data-urlencode "text=SAM copias: avisos de la VM configurados." \
        "https://api.telegram.org/bot$TELEGRAM_TOKEN/sendMessage" || true)
    if [ "$codigo" = "200" ]; then echo "Mensaje de prueba enviado: mira Telegram."
    else echo "Telegram respondió $codigo: revisa los valores y borra /etc/sam-copias.env para volver a pedirlos."; fi
fi

echo "==> 5/5 Primera copia, ahora"
systemctl start sam-copia.service
ls -lh /var/backups/sam/
systemctl list-timers sam-copia.timer --no-pager
echo
echo "Listo. Ahora termina la parte del homelab (mira la guía)."
