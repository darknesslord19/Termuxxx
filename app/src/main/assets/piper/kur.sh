#!/data/data/com.termux/files/usr/bin/bash
# Sahra yerel ses kurulumu (Piper). Birkaç dakika sürer, internet gerekir.
set -e
export DEBIAN_FRONTEND=noninteractive
echo "== 1/3 Termux paketleri =="
pkg update -y
pkg install -y proot-distro
echo "== 2/3 Ubuntu =="
if [ ! -d "$PREFIX/var/lib/proot-distro/installed-rootfs/ubuntu" ]; then
  proot-distro install ubuntu
fi
echo "== 3/3 Piper ve sesler =="
proot-distro login ubuntu --bind "$HOME/sahra-piper:/mnt/sahra" -- bash -c \
  "apt update && apt install -y python3-venv ca-certificates && python3 -m venv ~/tts && ~/tts/bin/pip install piper-tts && ~/tts/bin/python /mnt/sahra/motor.py --indir"
touch "$HOME/sahra-piper/.kurulu"
echo
echo "Kurulum bitti. Sahra'ya dön, Ses ayarı > Yerel'den sesi seç."
