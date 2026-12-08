# Sahra komut satırı stilleri. Seçili stil: ~/.sahra/prompt.style
# Bu dosya Sahra tarafından yazılır; elle değiştirmek yerine Ayarlar > Komut satırı stili'ni kullan.
case $- in *i*) ;; *) return 0 ;; esac
__sahra_s="$(cat "$HOME/.sahra/prompt.style" 2>/dev/null)"
[ -z "$__sahra_s" ] && return 0
[ "$__sahra_s" = default ] && return 0

R='\[\e[0m\]'
G='\[\e[38;2;74;222;128m\]'
P='\[\e[38;2;180;140;255m\]'
C='\[\e[38;2;94;234;212m\]'
Y='\[\e[38;2;251;191;36m\]'
RD='\[\e[38;2;248;113;113m\]'
B='\[\e[38;2;96;165;250m\]'
D='\[\e[38;2;138;130;166m\]'
CY='\[\e[38;2;34;211;238m\]'
M='\[\e[38;2;244;114;182m\]'
AU='\[\e[38;2;224;178;79m\]'
OR='\[\e[38;2;251;146;60m\]'
LV='\[\e[38;2;196;160;255m\]'

# Git dalı (satır uzunluğunu bozmamak için \001 \002 kullanılır).
__sahra_git() {
  local b
  b=$(git symbolic-ref --short HEAD 2>/dev/null) || return 0
  printf ' \001\e[38;2;251;191;36m\002⎇ %s\001\e[0m\002' "$b"
}

# Komut süresi (2 sn ve üzeri gösterilir).
__sahra_dur() {
  __sahra_busy=1
  local d=$((SECONDS - ${__sahra_ts:-$SECONDS}))
  __sahra_dd=
  if [ "$d" -ge 2 ]; then
    __sahra_dd=$' \001\e[38;2;138;130;166m\002took '"$d"$'s\001\e[0m\002'
  fi
  __sahra_ts=
  __sahra_busy=
}

case "$__sahra_s" in
  sade)     PS1="${G}\w${R} ${P}❯${R} " ;;
  cerceve)  PS1="${P}╭─${R} ${C}\w${R}\n${P}╰─❯${R} " ;;
  sahra)    PS1="${LV}✦ sahra${R} ${C}\w${R} ${P}›${R} " ;;
  hacker)   PS1="${G}sahra@termux${R}${D}:${R}${B}\w${R}${D}\\\$${R} " ;;
  neon)     PS1="${CY}sahra${R}${M}⟫${R}${CY}\w${R} ${M}❯❯${R} " ;;
  kali)     PS1="${B}┌──(${R}${RD}sahra㉿termux${R}${B})-[${R}${D}\w${R}${B}]${R}\n${B}└─${R}${RD}\\\$${R} " ;;
  karsilama)
    printf '\e[38;2;196;160;255m✦ Sahra\e[0m \e[38;2;138;130;166m· hazır\e[0m\n\e[38;2;138;130;166mpkg install <paket>\e[0m\n\n'
    PS1="${G}\w${R} ${P}❯${R} " ;;
  altin)    PS1="${AU}\w ❯${R} " ;;
  matrix)   PS1="${G}[sahra]\w▌${R} " ;;
  gunbatimi) PS1="${OR}sahra \w${R} ${M}➤${R} " ;;
  kalin)    PS1="${P}┏━${R} ${C}\w${R}\$(__sahra_git)\n${P}┗━▶${R} " ;;
  sure)
    trap '[ -z "$__sahra_busy" ] && [ -z "$__sahra_ts" ] && __sahra_ts=$SECONDS' DEBUG
    PROMPT_COMMAND="__sahra_dur${PROMPT_COMMAND:+;$PROMPT_COMMAND}"
    PS1="${C}\w${R}\${__sahra_dd}\n${P}❯${R} " ;;
  kose)     PS1="${D}[${R}${C}\w${R}${D}]${R}${P}──▶${R} " ;;
esac
unset __sahra_s
