from vid import *; from concurrent.futures import ThreadPoolExecutor as X; import sys,subprocess
E=" Exact lip sync, natural Egyptian Arabic accent from Cairo, every word clear. Says only the given words, once. Realistic movie drama, natural skin, faces and clothes do not change, correct hands. One continuous shot, no cuts. No music, no subtitles, no text, no extra people."
S="a deep arrogant male voice of a 28 year old"
J=dict(
n1=("fr_sf.jpg",3,f'The man looks down with contempt at someone to the left of the camera and right away shouts in {S}: "اِشتَغَل وإنتَ ساكِت يالا!" then closes his mouth and smirks. Medium close up, face fully visible, steady camera.'),
n2=("fr_s2.jpg",6,f'The big man in the foreground, seen from behind, right away says in {S}: "مِيت كيلو يا زياد! يَلّا!" and points at the barbell. The young man in yellow looks up worried and answers quietly in a low mature male voice: "دَه كِتير عَليّا يا كوتش." The big man, still from behind, answers mockingly: "يِبقى رَوَّح نام في بيتكُم!" and the young man lowers his eyes. Slow push in on the young man, his face fully visible.'),
n3=("in_z.jpg",3,'The young man is trapped under the heavy barbell on his chest, straining, and right away shouts for help in a low mature male strained voice: "حَد يِشيل البار!" The bar does not move. His mouth is fully visible. Steady close shot.'),
n4=("fr_sf.jpg",3,f'The man holds a plain black smartphone low in front of his chest filming something below the camera, laughs cruelly and right away says in {S}: "مَحَدِّش يِقَرَّب مِنُّه! سيبوه يِتعَلِّم الأَدَب!" Medium close up, the phone never covers his face.'),
n5=("in_y.jpg",5,f'The man in the blue uniform stands still and looks calmly at someone in front of him. From behind the camera an unseen man shouts in {S}: "مِيَّه وأَربِعين كيلو! وَرّينا نَفسَك!" The man in blue slowly pulls off one yellow rubber glove while staring, then says in a calm deep confident voice: "زَوِّد كَمان عِشرين." Slow push in to his face, his mouth fully visible.'))
def f(k):
    i,s,p=J[k]; r=start(i,p+E,s,"grok-imagine-video-1.5-lite")
    if not r.get("request_id"): return k,r
    w=wait(r["request_id"],k+".mp4",90); c=w.get("usage",{}).get("cost_in_usd_ticks",0)/1e10 if isinstance(w,dict) else (r,w)
    return k,c,w if not c else ""
if __name__=="__main__":
    with X(5) as p:
        for r in p.map(f,sys.argv[1:] or J): print(*r)
