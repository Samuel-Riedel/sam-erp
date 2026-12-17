#!/usr/bin/env bash
# SAM: downloads the production database copies from the Google Cloud VM to the homelab's second disk.
#
# Run every hour by cron on the homelab (the homelab is not always on: each run fetches every copy it
# is missing). Then:
#  - diarias/   : the newest 30 daily copies.
#  - mensuales/ : the first copy of each month, for the last 12 months (a hard link, no extra space).
#  - tells the VM the download worked ("recibido"), so the VM can warn if the homelab stops fetching.
set -euo pipefail

# The domain, not the IP: the VM has an ephemeral IP that can change (the DNS record is updated then).
VM="${SAM_COPIAS_VM:-samcopias@sam.samuelriedel.com}"
LLAVE="${SAM_COPIAS_LLAVE:-$HOME/.ssh/sam_copias}"
DESTINO="${SAM_COPIAS_DESTINO:-/mnt/hdd2/sam-backups}"
SSH="${SAM_COPIAS_SSH:-ssh -i $LLAVE -o BatchMode=yes -o ConnectTimeout=20 -o StrictHostKeyChecking=accept-new}"
DIARIAS=30
MESES=12

mkdir -p "$DESTINO/diarias" "$DESTINO/mensuales"
# Only one run at a time (a slow download must not overlap the next hour's run).
exec 9> "$DESTINO/.descargando.lock"
flock -n 9 || { echo "$(date '+%F %T') Ya hay una descarga en marcha"; exit 0; }

# --ignore-existing: a copy already here is never downloaded again; nothing is ever deleted by rsync.
salida=$(rsync -rt --ignore-existing --include='sam-*.dump' --exclude='*' --out-format='%n' \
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

if [ -n "$nuevas" ]; then
    echo "$(date '+%F %T') Descargadas: $(echo $nuevas)"
fi
