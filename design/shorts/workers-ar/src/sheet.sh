export NODE_PATH=$(npm root -g); mkdir -p t fr; rm -f t/[0-9]*.jpg; node shot.js at $1; ffmpeg -v error -y -framerate 1 -i t/%02d.jpg -vf "scale=${2:-400}:-1,tile=${3:-5x2}" -frames:v 1 t/s.jpg
