from tts import *; from concurrent.futures import ThreadPoolExecutor as X; import sys
C=", cinematic TV drama score, no vocals, high fidelity, wide stereo, 90 bpm, D minor"
M=dict(
mA=(36,"Crowd showdown tension, starts at once: ticking muted percussion, low pulsing analog bass, plucked oud motif of four notes, strings climbing slowly all the way to a peak with a hard sudden stop at the very end"+C),
mB=(14,"Heroic victory lift, full power on the first beat: huge taiko drums, deep brass, soaring strings playing the oud motif, proud, goosebumps"+C),
mC=(26,"Intimate office scene: warm felt piano and soft solo cello, human and proud, then after 15 seconds a cold low synth drone creeps in and the piano turns worried"+C),
mD=(34,"Smooth villain theme: slinky fretless bass, finger snaps, brushed drums, sly muted oud and dark strings, arrogant and dangerous, lots of space for speech"+C),
mE=(46,"Confident coaching montage: warm modern middle eastern beat, clean punchy drums, deep 808, plucked oud loop, focused and motivating, steady, leaves space for a speaking voice, lifts up in the last 8 seconds"+C),
mF=(20,"Quiet dawn hope: solo acoustic oud, soft pads, gentle pulse growing warmer and happier as friends arrive"+C),
mG=(16,"Cliffhanger confrontation: starts with a deep sub impact, cold drone, slow heartbeat drum, scraping strings tighten to a single unresolved high note and then cut"+C))
F=dict(
load=(2.5,"two heavy iron weight plates slammed one after another onto an olympic barbell sleeve, close up, loud metal clanks, gym reverb"),
unrack=(2,"heavy loaded barbell lifted off steel rack hooks, plates clatter, weight settles, close up"),
press=(3.5,"strong man slowly pressing a huge barbell, controlled deep exhale through teeth, plates trembling, close up, no words"),
crowd=(4,"group of twenty men in a gym explode in amazed cheers and clapping, whistles, indoor reverb, no clear words"),
ooh=(2.5,"group of men in a gym react with a low impressed oooh then silence, no clear words"),
badge=(1.2,"plastic ID card tossed onto a wooden desk, slides, close up"),
cloth=(1.3,"folded cotton shirt handed over, soft fabric rustle, close up"),
buzz=(1.6,"smartphone vibrates twice on a wooden desk, close up"),
tap=(1.2,"finger taps three times on a whiteboard, close up, dry"),
marker=(1.3,"marker writes one short stroke on a whiteboard, squeak, close up"),
grab=(.9,"hand suddenly grabs a forearm, fast cloth and skin impact, close up"),
switch=(2.5,"big wall light switch clunk, then fluorescent gym lights flicker and hum on one after another"),
door=(2.2,"heavy glass gym door opens slowly with a low creak, outside dawn air"),
steps4=(2.5,"four people in sneakers walk into a gym on rubber floor, friendly"),
slow=(3,"slow confident leather shoe footsteps, four steps, large empty gym, reverb"),
cup=(1,"paper coffee cup crushed slowly in a fist, close up"),
braam=(4,"massive dark cinematic braam with sub bass and metallic tail, movie trailer"),
sub=(3,"deep smooth sub bass drop, cinematic, long tail"),
stab=(2.5,"short dissonant string section stab, suspense, orchestral hall tail"),
suck=(1.5,"reverse cymbal and air suck up into sudden silence"),
clock=(5,"wall clock ticking in a quiet large room, close, tense"),
count=(1.2,"digital countdown number flips with a heavy mechanical thunk"),
air=(1.2,"smooth airy interface swipe with a soft low thump, premium"),
okk=(1,"bright warm confirm chime, two soft notes, premium app"),
bad=(.9,"low soft double thud, negative, premium app"),
spine=(1,"body straightens, fabric stretch and a soft satisfying low pop"),
inhale=(1.6,"man takes one deep nasal breath and braces, close up"),
dawn=(8,"early morning city ambience from inside a gym, faint birds, distant street, no voices, no music"))
def f(k):
    try:
        if k in M: s,p=M[k]; u="music"; b=dict(prompt=p,music_length_ms=s*1000,force_instrumental=True)
        else: s,p=F[k]; u="sound-generation"; b=dict(text=p,duration_seconds=s,prompt_influence=.6)
        a=post(f"https://api.elevenlabs.io/v1/{u}?output_format=mp3_44100_192",json.dumps(b).encode(),{**H,"Content-Type":"application/json"}); open(f"fx2/{k}.mp3","wb").write(a); return k,len(a)
    except Exception as e: return k,"FAIL",e
if __name__=="__main__":
    with X(2) as p, X(3) as q:
        a=[p.submit(f,k) for k in (sys.argv[1:] or M) if k in M]; b=[q.submit(f,k) for k in (sys.argv[1:] or F) if k in F]
        for r in a+b: print(*r.result(),flush=True)
    print(left())
