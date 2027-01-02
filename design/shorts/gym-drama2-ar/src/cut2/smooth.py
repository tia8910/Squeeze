import subprocess,numpy as np
def m(f,a,b):
    x=np.frombuffer(subprocess.run(f"ffmpeg -v error -ss {a} -t {b-a} -i {f} -vf scale=90:160,format=gray -f rawvideo -".split(),capture_output=True).stdout,np.uint8).reshape(-1,160,90).astype(float)[:,20:120]
    d=np.abs(np.diff(x,axis=0)).mean((1,2)); return f"frozen {100*(d<.25*np.median(d)).mean():.0f}% uneven {d.std()/d.mean():.2f}"
for n,a,b in(("seif",10,13.8),("office",35,41.4),("shirt",41.8,45.8),("phone",47,54),("board",57.3,62.3),("arm",71,76.8),("happy",106.2,112.2),("evening",117.6,124)):
    print(n,"| before:",m("../final/Gym-Worker-ep2-new-part1.mp4",a,b),"| now:",m("../final/Gym-Worker-episode-2-v2-send.mp4",a,b))
