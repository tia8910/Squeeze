O=../final/Muscles-talk-episode-2-v3.mp4
L=$(ffmpeg -f f32le -ar 48000 -ac 1 -i mix.f32 -af loudnorm=I=-14:TP=-1.5:print_format=json -f null - 2>&1 | grep input_i | grep -o '\-[0-9.]*'); G=$(python3 -c "print(-14.5-($L))"); echo loud $L gain $G
ffmpeg -v error -y -framerate 30 -i fr/%05d.jpg -f f32le -ar 48000 -ac 1 -i mix.f32 -vf "scale=out_color_matrix=bt709:out_range=tv,format=yuv420p" -af "volume=${G}dB,aresample=192000,alimiter=limit=0.8:level=0:attack=3:release=60,aresample=48000" -c:v libx264 -preset veryfast -crf 20 -maxrate 9M -bufsize 18M -c:a aac -b:a 256k -colorspace bt709 -color_primaries bt709 -color_trc bt709 -movflags +faststart -shortest $O
ffmpeg -i $O -af volumedetect -vn -f null - 2>&1 | grep max_vol
