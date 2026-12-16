#!/usr/bin/env bash
# =============================================================================
# Prepares a NEW Ubuntu 24.04 VM (Google Cloud e2-micro) to run SAM. Run it
# ONCE, on the VM, as your normal user (not root):
#
#   bash deploy/preparar-vm.sh
#
# What it does (each step can be re-run safely):
#   1. Updates the system and turns on automatic security updates.
#   2. Installs Docker Engine + Compose from Docker's official repository.
#   3. Opens ports 80 and 443 in the VM's own firewall. Google's Ubuntu images
#      allow everything here (Google's own cloud firewall does the filtering);
#      some other clouds' images (e.g. Oracle) block them with iptables.
#   4. Adds 2 GB of swap if the VM has less than 4 GB of RAM (e2-micro: 1 GB).
#   5. Limits Docker's log files (max 3 x 10 MB per container) so they never
#      fill the 30 GB disk.
# Afterwards: log out and back in (so "docker" works without sudo).
# =============================================================================
set -euo pipefail

echo "== 1/5 Actualizando el sistema"
sudo apt-get update -y
sudo DEBIAN_FRONTEND=noninteractive apt-get upgrade -y
sudo DEBIAN_FRONTEND=noninteractive apt-get install -y ca-certificates curl git unattended-upgrades iptables-persistent
sudo dpkg-reconfigure -f noninteractive unattended-upgrades

echo "== 2/5 Instalando Docker"
if ! command -v docker >/dev/null; then
	sudo install -m 0755 -d /etc/apt/keyrings
	sudo curl -fsSL https://download.docker.com/linux/ubuntu/gpg -o /etc/apt/keyrings/docker.asc
	sudo chmod a+r /etc/apt/keyrings/docker.asc
	. /etc/os-release
	echo "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.asc] https://download.docker.com/linux/ubuntu ${VERSION_CODENAME} stable" \
		| sudo tee /etc/apt/sources.list.d/docker.list >/dev/null
	sudo apt-get update -y
	sudo apt-get install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
fi
sudo systemctl enable --now docker
sudo usermod -aG docker "$USER"

echo "== 3/5 Abriendo puertos 80 y 443 en el firewall de la VM"
abrir() { # protocol port
	if ! sudo iptables -C INPUT -p "$1" --dport "$2" -m state --state NEW -j ACCEPT 2>/dev/null; then
		# Just BEFORE a final "REJECT everything" rule if the image has one (Oracle), else at the end.
		local pos
		pos=$(sudo iptables -L INPUT -n --line-numbers | awk '$2 == "REJECT" {print $1; exit}')
		if [ -n "$pos" ]; then
			sudo iptables -I INPUT "$pos" -p "$1" --dport "$2" -m state --state NEW -j ACCEPT
		else
			sudo iptables -A INPUT -p "$1" --dport "$2" -m state --state NEW -j ACCEPT
		fi
	fi
}
abrir tcp 80
abrir tcp 443
abrir udp 443
sudo netfilter-persistent save

echo "== 4/5 Memoria de intercambio (swap)"
ram_mb=$(free -m | awk '/^Mem:/ {print $2}')
if [ "$ram_mb" -lt 4000 ] && [ ! -f /swapfile ]; then
	sudo fallocate -l 2G /swapfile
	sudo chmod 600 /swapfile
	sudo mkswap /swapfile
	sudo swapon /swapfile
	echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab >/dev/null
	echo "Swap de 2 GB creado (la VM tiene ${ram_mb} MB de RAM)."
else
	echo "Sin cambios (RAM: ${ram_mb} MB)."
fi

echo "== 5/5 Limite de tamaño de los logs de Docker"
if [ ! -f /etc/docker/daemon.json ]; then
	echo '{ "log-driver": "json-file", "log-opts": { "max-size": "10m", "max-file": "3" } }' \
		| sudo tee /etc/docker/daemon.json >/dev/null
	sudo systemctl restart docker
	echo "Logs limitados a 3 archivos de 10 MB por contenedor."
else
	echo "Sin cambios: /etc/docker/daemon.json ya existe."
fi

echo
echo "Listo. Cierre la sesión SSH (exit) y vuelva a entrar para usar docker sin sudo."
echo "Reglas de entrada actuales:"
sudo iptables -L INPUT -n --line-numbers | head -12
