from vid import *; from concurrent.futures import ThreadPoolExecutor as X; import sys
E=" Realistic movie drama, real human weight and speed, natural skin and cloth movement, faces do not change, correct hands. One continuous shot, no cuts. No music, no text, no extra people."
J=dict(
c1=("fr_s1.jpg",5,"The big man in black throws the white towel hard, it flies and hits the cleaner in the face and drops onto his shoulder. The cleaner stops mopping, stays still and calm, slowly turns his head and looks at him without speaking. The big man says a short angry sentence. Handheld camera pushes in slowly towards the cleaner's face."),
c2=("fr_s2.jpg",6,"The big man in the foreground, seen from behind, talks and points at the barbell with his hand. The young man in yellow listens, glances back at the heavy barbell, swallows, looks up at him again and answers with one short quiet sentence, then lowers his eyes. Slow camera push in on the young man's face."),
c3=("fr_s3b.jpg",5,"The man lowers the heavy barbell down to his chest, his wide arms shaking, the bar touches his chest and gets stuck there. He pushes with all his strength, teeth clenched, body trembling, but the bar stays stuck on his chest. Camera slowly moves closer. The bench stays flat."),
c4=("fr_sf.jpg",4,"He raises a plain black smartphone in his right hand in front of his chest, filming something below the camera, and laughs with a cruel mocking smile, then makes a stop gesture to others with his left hand while talking. Camera slightly handheld."),
c5=("fr_mop.jpg",3,"His calm face turns serious. He lets go of the mop, the mop falls to the floor beside him, and he walks forward fast and determined, straight towards the camera and past it. Low camera."),
c6=("fr_sf.jpg",6,"He shouts angrily at someone in front of him, pointing with his finger, for two seconds. Then he stops, goes silent, his arm drops slowly, his eyes widen, and his arrogant look turns into shock and fear as he recognises something. Very slow camera push in to his eyes."),
c7=("fr_t1b.jpg",8,"The man on the bench does three slow perfect bench press repetitions: lowers the bar with full control until it lightly touches the middle of his chest, then presses it up smoothly until his arms are straight. Feet stay flat on the floor and do not move, hands stay fixed on the bar at the same width. The cleaner behind him watches calmly with open hands, not touching the bar. Locked camera on a tripod, no camera movement."),
c8=("fr_m.jpg",4,"The hands slowly turn the gold medal, a thumb wipes the dust across the deep scratches, warm light glints over the gold. Very slow camera push in."))
def f(k):
    i,s,p=J[k]; r=start(i,p+E,s,"grok-imagine-video-1.5-lite")
    if not r.get("request_id"): return k,r
    return k,wait(r["request_id"],k+".mp4",100)
if __name__=="__main__":
    with X(8) as p:
        for r in p.map(f,sys.argv[1:] or J): print(*r)
