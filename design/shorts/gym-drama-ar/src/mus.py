from tts import *; from concurrent.futures import ThreadPoolExecutor as X
Q=dict(
m1=(24,"Dark tense cinematic underscore, continuous from the very first second, low pulsing synth bass, ticking clock percussion, subtle middle eastern oud tremolo, pressure slowly rising all the way, no silence, no melody, no vocals, 90 bpm"),
m2=(12,"Epic heroic moment that starts immediately at full power on the first beat: huge taiko drums, deep brass, strings and electric oud riff, proud and heavy, gym champion entrance, no intro, no vocals, 90 bpm"),
m3=(36,"Confident modern middle eastern trap instrumental, steady from the first second, clean punchy drums, deep 808 bass, plucked oud loop, focused and motivating, leaves space for a speaking voice, energy rises in the last 8 seconds, no vocals, 90 bpm"),
m4=(18,"Mysterious suspense ending cue, starts immediately, lonely low piano notes, soft oud, deep drone, slow heartbeat kick, unresolved final note with long reverb, cinematic drama cliffhanger, no vocals"))
def f(k):
    s,p=Q[k]
    try: a=post("https://api.elevenlabs.io/v1/music?output_format=mp3_44100_128",json.dumps(dict(prompt=p,music_length_ms=s*1000,force_instrumental=True)).encode(),{**H,"Content-Type":"application/json"}); open(f"fx/{k}.mp3","wb").write(a); return k,len(a)
    except Exception as e: return k,"FAIL",e
with X(4) as p:
    for r in p.map(f,Q): print(*r)
print(left())
