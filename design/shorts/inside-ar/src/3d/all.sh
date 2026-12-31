cd "$(dirname "$0")"
v/bin/python neuron.py -- > n.log 2>&1
v/bin/python fibre.py -- > p.log 2>&1
v/bin/python grow.py -- > m.log 2>&1
SQ=1 v/bin/python fibre.py -- > s.log 2>&1
v/bin/python mystery.py -- > x.log 2>&1
for d in N P M S X; do echo $d $(ls $d | wc -l); done
