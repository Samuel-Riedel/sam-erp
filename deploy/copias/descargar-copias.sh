#!/usr/bin/env bash
# SAM: downloads the production database copies from the Google Cloud VM to the homelab's second disk.
#
# Run every hour by cron on the homelab (the homelab is not always on: each run fetches every copy it
# is missing). Then:
#  - diarias/   : the newest 30 daily copies.
#  - mensuales/ : the first copy of each month, for the last 12 months (a hard link, no extra space).
#  - reemplazadas/<date-time>/ : the older version of a daily copy that the VM made again the same day
#    (e.g. a manual copy before a deploy, then the 11 p.m. one). Kept 30 days.
#  - tells the VM the download worked ("recibido"), so the VM can warn if the homelab stops fetching.
set -euo pipefail

# The domain, not the IP: the VM has an ephemeral IP that can change (the DNS record is updated then).
VM="${SAM_COPIAS_VM:-samcopias@sam.samuelriedel.com}"
LLAVE="${SAM_COPIAS_LLAVE:-$HOME/.ssh/sam_copias}"
DESTINO="${SAM_COPIAS_DESTINO:-/mnt/hdd2/sam-backups}"
SSH="${SAM_COPIAS_SSH:-ssh -i $LLAVE -o BatchMode=yes -o ConnectTimeout=20 -o StrictHostKeyChecking=accept-new}"
DIARIAS=30
MESES=12
DIAS_REEMPLAZADAS=30

mkdir -p "$DESTINO/diarias" "$DESTINO/mensuales" "$DESTINO/reemplazadas"
# Only one run at a time (a slow download must not overlap the next hour's run).
exec 9> "$DESTINO/.descargando.lock"
flock -n 9 || { echo "$(date '+%F %T') Ya hay una descarga en marcha"; exit 0; }

# The VM names copies by day and replaces the file if it makes a second copy that day (the 11 p.m.
# copy after a manual one). rsync's normal check (size + modification time, kept by -t) downloads a
# copy again when it changed on the VM; --backup moves the old local version to reemplazadas/ instead
# of losing it. rsync never deletes anything here.
reemplazadas="$DESTINO/reemplazadas/$(date '+%F_%H%M%S')"
salida=$(rsync -rt --backup --backup-dir="$reemplazadas" --include='sam-*.dump' --exclude='*' --out-format='%n' \
               -e "$SSH" "$VM:" "$DESTINO/diarias/")   # if rsync fails, set -e stops here: no "recibido"
nuevas=$(echo "$salida" | grep '\.dump$' || true)
$SSH "$VM" recibido

# Monthly copies: the oldest daily copy of each month becomes that month's copy.
for copia in $(ls -1 "$DESTINO/diarias" | grep -E '^sam-[0-9]{4}-[0-9]{2}-[0-9]{2}\.dump$' | sort); do
    mes=${copia:4:7}
    ls "$DESTINO/mensuales/sam-$mes"-*.dump > /dev/null 2>&1 || ln "$DESTINO/diarias/$copia" "$DESTINO/mensuales/$copia"
done

# Delete what is past its keep time (names sort by date).
ls -1 "$DESTINO/diarias"/sam-*.dump 2>/dev/null | sort -r | tail -n +$((DIARIAS + 1)) | xargs -r rm -f --
ls -1 "$DESTINO/mensuales"/sam-*.dump 2>/dev/null | sort -r | tail -n +$((MESES + 1)) | xargs -r rm -f --
rmdir "$reemplazadas" 2>/dev/null || true   # nothing was replaced this time
find "$DESTINO/reemplazadas" -mindepth 1 -maxdepth 1 -type d -mtime +$DIAS_REEMPLAZADAS -exec rm -rf -- {} +

if [ -n "$nuevas" ]; then
    echo "$(date '+%F %T') Descargadas: $(echo $nuevas)"
fi
