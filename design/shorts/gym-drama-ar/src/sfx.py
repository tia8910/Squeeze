from tts import *; from concurrent.futures import ThreadPoolExecutor as X; import sys
F=dict(
amb=(14,"quiet indoor gym room tone, low ventilation hum, very distant weights clinking, no voices, no music",.5),
towel=(1.2,"wet towel whooshes through the air and slaps hard on a man's face, close up, dry",.7),
hit=(3,"deep cinematic impact hit, sub bass drop, dark trailer boom with short metallic tail",.6),
gasp=(2,"small crowd of men in a gym go quiet with a low shocked murmur gasp",.5),
plate=(1.6,"heavy iron weight plate slides and slams onto a steel barbell, close up, loud metal clank",.7),
creak=(3,"heavy loaded barbell bending, steel creaking under strain, tense",.6),
strain=(4,"young man straining and grunting under a very heavy barbell, short shaky breaths, teeth clenched, close up, no words",.6),
heart=(6,"slow deep heartbeat, close, tense, cinematic, 70 bpm, no music",.7),
phone=(1,"smartphone video recording start beep",.7),
laugh=(3,"three young men in a gym snickering mockingly in the background, no words",.5),
mop=(1.6,"wooden mop handle falls and clatters on a rubber gym floor, close up",.7),
steps=(3,"heavy work boots walking fast and determined on rubber floor, close up, six steps",.7),
glove=(1,"rubber gloves tightly gripping a steel bar, squeak, close up",.7),
rack=(2,"very heavy loaded barbell slams into steel rack hooks, huge metal clang with ringing tail, gym reverb",.7),
breath=(3,"young man gasping for air in relief after nearly being crushed, heavy breathing, no words",.6),
whoosh=(1,"fast cinematic whoosh transition, airy, clean",.6),
riser=(4,"dark cinematic tension riser building up then sudden stop",.6),
freeze=(1.2,"time freeze effect, quick reverse suck then soft digital glassy hit",.6),
tick=(.6,"clean futuristic interface confirm tick, short and crisp",.7),
wrong=(.8,"short low digital error buzz, soft, modern",.7),
bone=(1,"soft body joint click with muscle stretch, satisfying lock in place",.6),
stomp=(.8,"shoe plants firmly on rubber gym floor, single solid thud",.7),
slide=(1.4,"steel safety bar slides and locks into power rack, solid metal click",.7),
rep=(1.5,"barbell with small plates gently rattles as a man presses it, one controlled exhale",.6),
coin=(2.5,"heavy gold medal drops on rubber floor, metallic ring, spins and settles, close up",.7),
rub=(2,"thumb rubbing dust off scratched metal, close up, quiet",.6),
ding=(1,"pleasant soft pop and sparkle notification for a follow button",.6),
mystery=(5,"dark mysterious low drone with a distant single piano note, suspense ending",.5))
def f(k):
    d,p,i=F[k]
    try: a=post("https://api.elevenlabs.io/v1/sound-generation?output_format=mp3_44100_128",json.dumps(dict(text=p,duration_seconds=d,prompt_influence=i)).encode(),{**H,"Content-Type":"application/json"}); open(f"fx/{k}.mp3","wb").write(a); return k,len(a)
    except Exception as e: return k,"FAIL",e
def music(_):
    p="""Instrumental cinematic underscore for a gritty gym short drama, 82 seconds, no vocals. 0-5s: sudden dark low impact, tense pulse. 5-18s: sparse menacing bass pulse, ticking percussion, pressure rising. 18-24s: everything drops to a low drone, slow walk, anticipation. 24-31s: powerful heroic low brass and big drums hit. 31-60s: confident steady modern trap beat with warm oud and strings in the back, focused and clean, not busy. 60-67s: build up with drums and strings. 67-82s: drums stop, mysterious lonely piano and oud, suspense unresolved ending."""
    try: a=post("https://api.elevenlabs.io/v1/music?output_format=mp3_44100_128",json.dumps(dict(prompt=p,music_length_ms=82000,force_instrumental=True)).encode(),{**H,"Content-Type":"application/json"}); open("fx/music.mp3","wb").write(a); return "music",len(a)
    except Exception as e: return "music","FAIL",e
if __name__=="__main__":
    ks=sys.argv[1:] or list(F)
    with X(5) as p:
        m=p.submit(music,0) if len(sys.argv)==1 else None
        for r in p.map(f,ks): print(*r)
        if m: print(*m.result())
    print(left())
