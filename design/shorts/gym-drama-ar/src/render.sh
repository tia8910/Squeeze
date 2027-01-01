cd /tmp/claude-0/s/643875464020/scratchpad/drama; export NODE_PATH=$(npm root -g); rm -f out/*; N=$(python3 -c "import json;print(round(json.load(open('tl.json'))['X']['dur']*24))")
for i in 0 1 2 3; do node shot.js seq $i $N 4 & done; wait; echo "$N want, $(ls out | wc -l) have"
