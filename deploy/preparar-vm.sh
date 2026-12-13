#!/usr/bin/env bash
# =============================================================================
# Prepares a NEW Oracle Cloud VM (Ubuntu 24.04) to run SAM. Run it ONCE, on the
# VM, as the default "ubuntu" user:
#
#   bash deploy/preparar-vm.sh
#
# What it does (each step can be re-run safely):
#   1. Updates the system and turns on automatic security updates.
#   2. Installs Docker Engine + Compose from Docker's official repository.
#   3. Opens ports 80 and 443 in the VM's own firewall (Oracle's Ubuntu images
#      block everything except SSH with iptables, even if the cloud allows it).
#   4. Adds 2 GB of swap if the VM has less than 4 GB of RAM.
# Afterwards: log out and back in (so "docker" works without sudo).
# =============================================================================
set -euo pipefail

echo "== 1/4 Actualizando el sistema"
sudo apt-get update -y
sudo DEBIAN_FRONTEND=noninteractive apt-get upgrade -y
sudo DEBIAN_FRONTEND=noninteractive apt-get install -y ca-certificates curl git unattended-upgrades iptables-persistent
sudo dpkg-reconfigure -f noninteractive unattended-upgrades

echo "== 2/4 Instalando Docker"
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

echo "== 3/4 Abriendo puertos 80 y 443 en el firewall de la VM"
abrir() { # protocol port
	if ! sudo iptables -C INPUT -p "$1" --dport "$2" -m state --state NEW -j ACCEPT 2>/dev/null; then
		# Just BEFORE Oracle's final "REJECT everything" rule (or at the end if there is none).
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

echo "== 4/4 Memoria de intercambio (swap)"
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

echo
echo "Listo. Cierre la sesión SSH (exit) y vuelva a entrar para usar docker sin sudo."
echo "Reglas de entrada actuales:"
sudo iptables -L INPUT -n --line-numbers | head -12
