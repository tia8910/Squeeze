from tts import *; from concurrent.futures import ThreadPoolExecutor as X
T={"e2":"حُطّ السَّمَّاعَة، وSqueeze Fit هَيْنَبِّهَك بِالوَقْت، ويْشَجَّعَك كَمَان!","c3n":"بِتِلْعَب HIIT؟ بِيْنَبِّهَك قَبْل البْرِيك، وقَبْل مَا تِبْدَأ تَانِي!"}
def f(k): say(T[k],"v/"+k); return k,hear(f"v/{k}.mp3"),subprocess.run(["ffprobe","-v","error","-show_entries","format=duration","-of","csv=p=0",f"v/{k}.mp3"],capture_output=True,text=True).stdout
with X(2) as p:
    for r in p.map(f,T): print(*r)
