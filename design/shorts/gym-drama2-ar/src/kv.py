import json,subprocess,time
B="https://kinovi.ai/api/v1/"; RAW="https://raw.githubusercontent.com/tia8910/Squeeze/main/design/shorts/gym-drama-ar/characters/"
def call(p,b=None):
    a=["curl","-s","-m","60",B+p]+(["-H","Content-Type: application/json","-d",json.dumps(b)] if b else []); r=subprocess.run(a,capture_output=True,text=True).stdout
    try: return json.loads(r)
    except Exception: return {"raw":r[:300]}
bal=lambda:call("account").get("credits")
def job(model,inputs,out,t=100):
    r=call("jobs/createTask",dict(model=model,inputs=inputs)); i=r.get("taskId")
    if not i: return r
    open("tasks.txt","a").write(f"{i} {out}\n"); return poll(i,out,t)
def poll(i,out,t=100):
    e=time.time()+t
    while time.time()<e:
        d=call("jobs/recordInfo?taskId="+i); d=d.get("data",d); s=d.get("status")
        if s=="success":
            u=d["output"][0]; u=u["url"] if isinstance(u,dict) else u; c=subprocess.run(["curl","-s","-L","-m","60","-o",out,"-w","%{http_code} %{errormsg}",u],capture_output=True,text=True).stdout; return "ok",d.get("creditsUsed"),u,c
        if s=="fail": return "fail",d.get("error")
        time.sleep(3)
    return "running",i
