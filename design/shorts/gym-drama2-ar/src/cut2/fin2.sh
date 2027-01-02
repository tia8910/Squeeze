cd /tmp/claude-0/s/643875464020/scratchpad/ep4; bash render.sh > r.log 2>&1; cat r.done r.log; [ $(ls out | wc -l) = 3138 ] || exit 1
S="select='not(between(n,719,830)+between(n,1103,1125)+between(n,1344,1369))',setpts=N/24/TB"; O=../final/Gym-Worker-episode-2-v3
ffmpeg -v error -y -framerate 24 -i out/%05d.jpg -i mix.wav -vf "$S" -t 124.05 -pix_fmt yuv420p -c:v libx264 -preset fast -crf 23 -maxrate 3300k -bufsize 7M -c:a aac -b:a 192k -movflags +faststart $O-send.mp4 &
ffmpeg -v error -y -framerate 24 -i out/%05d.jpg -i mix.wav -vf "$S,scale=720:-2" -t 124.05 -pix_fmt yuv420p -c:v libx264 -preset fast -crf 25 -c:a aac -b:a 160k -movflags +faststart ../final/ep2-repo.mp4 & wait
ls -la $O-send.mp4 ../final/ep2-repo.mp4
ffmpeg -v error -y -i $O-send.mp4 -vf "fps=1/2.6,scale=160:-1,tile=12x4" -frames:v 1 d.jpg &
(ffmpeg -v error -y -i $O-send.mp4 -vn -b:a 128k s_mix.mp3; curl -s -m 100 https://api.elevenlabs.io/v1/speech-to-text -H "xi-api-key: set-by-proxy" --form-string model_id=scribe_v2 --form-string language_code=ar -F "file=@s_mix.mp3" > stt.json; python3 - <<'P'
import json,numpy as np
d=json.load(open("stt.json"));print(d["text"])
W=json.load(open("tl.json"))["W"]; st=np.array([x["start"] for x in d["words"] if x["type"]=="word"])
def m(a):
    return a-sum(n/24 for c,n in((34.6,112),(46.9,23),(57.1,26)) if a>c)
for k in W:
    if k.startswith("s0b"): continue
    v=[m(a) for a,b in W[k] if a<124.2 and not 46<a<46.9]
    if v: o=[st[np.abs(st-a).argmin()]-a for a in v]; print(k,round(float(np.median(o)),2),round(float(np.abs(o).max()),2))
P
) &
python3 - <<'P'
import subprocess,numpy as np
x=np.frombuffer(subprocess.run("ffmpeg -v error -i ../final/Gym-Worker-episode-2-v3-send.mp4 -vf scale=90:160,format=gray -f rawvideo -".split(),capture_output=True).stdout,np.uint8).reshape(-1,160,90).astype(float)
d=np.abs(np.diff(x,axis=0)).mean((1,2)); k=12
print("still spots:"," ".join(f"{i/24:.1f}:{d[i:i+k].mean():.2f}" for i in range(0,len(d),k) if d[i:i+k].mean()<.6))
P
wait
