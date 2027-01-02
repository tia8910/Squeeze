cd /tmp/claude-0/s/643875464020/scratchpad/ep4; export NODE_PATH=$(npm root -g); rm -f out/* r.done; N=$(python3 -c "import json;print(round(json.load(open('tl.json'))['X']['mido']*24))")
for i in 0 1 2 3; do node shot.js seq $i $N 4 & done; wait; echo "$N want, $(ls out | wc -l) have" > r.done
