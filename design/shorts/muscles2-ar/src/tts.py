import json,sys,base64,subprocess,urllib.request,urllib.error,time
V="wxweiHvoC2r2jFM7mS8b"; H={"xi-api-key":"set-by-proxy"}
def post(url,data,headers):
    for k in range(4):
        try: return urllib.request.urlopen(urllib.request.Request(url,data,headers),timeout=120).read()
        except urllib.error.HTTPError as e:
            print("ERR",e.code,e.read()[:300])
            if e.code in(429,500,502,503): time.sleep(6); continue
            raise
def say(text,out,st=.45,seed=None,V=V):
    b={"text":text,"model_id":"eleven_v4","voice_settings":{"stability":st,"similarity_boost":.85,"use_speaker_boost":True},"language_code":"ar"}
    if seed: b["seed"]=seed
    d=json.loads(post(f"https://api.elevenlabs.io/v1/text-to-speech/{V}/with-timestamps?output_format=mp3_44100_128",json.dumps(b).encode(),{**H,"Content-Type":"application/json"}))
    open(out+".mp3","wb").write(base64.b64decode(d["audio_base64"])); json.dump(d.get("alignment"),open(out+".json","w"),ensure_ascii=False)
def hear(f):
    r=subprocess.run(["curl","-s","-m","120","https://api.elevenlabs.io/v1/speech-to-text","-H","xi-api-key: set-by-proxy","--form-string","model_id=scribe_v2","--form-string","language_code=ar","-F","file=@"+f],capture_output=True,text=True).stdout
    d=json.loads(r); return d.get("text") or r[:300]
def left():
    d=json.loads(urllib.request.urlopen(urllib.request.Request("https://api.elevenlabs.io/v1/user/subscription",headers=H)).read()); return d["character_limit"]-d["character_count"]
