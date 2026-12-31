import json,base64,urllib.request,urllib.error
def edit(src,prompt,out,ar="9:16"):
    b=dict(model="grok-imagine-image-2.0",prompt=prompt,response_format="b64_json",aspect_ratio=ar,resolution="1k",quality="medium",image={"type":"image_url","url":"data:image/jpeg;base64,"+base64.b64encode(open(src,"rb").read()).decode()})
    try: d=json.loads(urllib.request.urlopen(urllib.request.Request("https://api.x.ai/v1/images/edits",json.dumps(b).encode(),{"Authorization":"Bearer proxy-injected","Content-Type":"application/json","User-Agent":"curl/8"}),timeout=170).read())
    except urllib.error.HTTPError as e: return out,e.code,e.read()[:400]
    x=d["data"][0]; open(out,"wb").write(base64.b64decode(x["b64_json"])) if x.get("b64_json") else urllib.request.urlretrieve(x["url"],out); return out,"ok",d.get("usage")
