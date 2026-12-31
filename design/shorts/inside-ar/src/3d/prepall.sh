cd "$(dirname "$0")"   # turns finished frames into full size ones while the rest still renders
for k in $(seq 1 700); do n=0; for x in "E 46" "N 256" "P 112" "M 300" "S 106" "X 348"; do set -- $x; [ $(ls up/$1 | wc -l) -ge $(( $2 - 1 )) ] && { n=$((n+1)); continue; }; ../cv/bin/python prep.py $1 $2; done; [ $n = 6 ] && exit; sleep 45; done
