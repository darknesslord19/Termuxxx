#!/data/data/com.termux/files/usr/bin/bash
cd "$HOME/sahra-piper" || exit 1
nohup proot-distro login ubuntu --bind "$HOME/sahra-piper:/mnt/sahra" -- /root/tts/bin/python /mnt/sahra/motor.py > "$HOME/sahra-piper/motor.log" 2>&1 < /dev/null &
