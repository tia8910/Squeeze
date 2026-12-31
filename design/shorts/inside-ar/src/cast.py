import json,base64,urllib.request,urllib.error,sys
from concurrent.futures import ThreadPoolExecutor as X
def gen(prompt,out,ar="9:16"):
    b=dict(model="grok-imagine-image-2.0",prompt=prompt,response_format="b64_json",aspect_ratio=ar,resolution="1k",quality="medium")
    try: d=json.loads(urllib.request.urlopen(urllib.request.Request("https://api.x.ai/v1/images/generations",json.dumps(b).encode(),{"Authorization":"Bearer proxy-injected","Content-Type":"application/json","User-Agent":"curl/8"}),timeout=110).read())
    except urllib.error.HTTPError as e: return out,e.code,e.read()[:300]
    x=d["data"][0]; open(out,"wb").write(base64.b64decode(x["b64_json"])); return out,"ok",d.get("usage")
S=" Photorealistic cinematic film still, full frame camera, 50mm lens, natural skin texture with light sweat, crisp focus on the person, soft background. No text, no logos, no brand marks anywhere. The gym is an old brick and concrete warehouse at dusk: tall windows, haze, iron racks out of focus, warm amber light from one side and cool blue shadows."
P=dict(
A1="A fictional Egyptian man, 24, soft average build, big curly dark hair held by a mustard headband, short stubble, round friendly face, mustard yellow gym t-shirt with sleeves, over-ear headphones round his neck. Three quarter view from the waist up, he lazily holds one black hexagonal dumbbell at the top of a biceps curl near his shoulder, but he is completely lost in a daydream: eyes drifting up and away to the upper corner, dreamy half smile. Clear space above his head.",
B1="A fictional Egyptian man, 27, athletic lean muscular build, very short faded black hair, neat short beard, strong brows, dark teal sleeveless training top. Three quarter view from the waist up, he holds one black hexagonal dumbbell at the top of a biceps curl near his shoulder, eyes locked down on his own flexed biceps with total concentration, jaw set, veins in the forearm. The flexed arm is the hero of the frame. Clear space above his head.",
C1="A fictional Egyptian man, 31, very big powerlifter build, shaved head, full thick black beard, dark grey t-shirt with sleeves, lifting belt, black shorts. Full body, he stands tall at the top of a heavy barbell deadlift, large plain black plates, chalk dust in the air around his hands, fierce determined face looking straight ahead. Low camera angle. Clear space above his head.")
if __name__=="__main__":
    with X(3) as p:
        for r in p.map(lambda k:gen(P[k]+S,f"g/{k}.jpg"),sys.argv[1:] or P): print(r)
