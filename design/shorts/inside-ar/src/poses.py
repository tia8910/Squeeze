import sys; from edit import edit
from concurrent.futures import ThreadPoolExecutor as X
Q=" Keep the exact same man, face, hair, clothes, gym, camera position, framing and light as the picture. Photorealistic film still, no text, no logos."
P=dict(
A4=("A1","Same shot a moment later: he lowers the dumbbell and is half way down, the elbow of the near arm bent at ninety degrees, forearm level with the floor, dumbbell in the same hand in front of his waist. He still daydreams, eyes up and away."+Q),
B5=("B4","Same shot a moment later: the same near arm goes lower, the elbow opens to about one hundred and forty degrees, the forearm points down and forward, the same dumbbell in the same hand now in front of his hip. The other arm stays as it is, empty and out of view."+Q),
A2=("A1","Same shot a moment earlier: the arm that holds the dumbbell now hangs straight down at his side, dumbbell by his thigh at the bottom of the curl, elbow straight. He still daydreams, eyes up and away."+Q),
B2=("B1","Same shot a moment earlier: the arm that holds the dumbbell now hangs straight down at his side, dumbbell by his thigh at the bottom of the curl, elbow almost straight, his eyes still locked on that upper arm."+Q),
B4=("B1","Same shot a moment later: he lowers the dumbbell slowly and is half way down, the elbow bent at ninety degrees, forearm level with the floor, dumbbell in front of his waist, biceps still tight, eyes on the biceps."+Q),
B6=("B1","Same man at the top of the curl, the dumbbell near his shoulder, but now he has turned his face to the camera and smiles with quiet confidence, looking straight into the lens."+Q),
B3=("B1","Extreme close up portrait of this same man, his face fills the whole frame from eyebrows to beard, looking straight into the lens with total focus, both dark brown eyes wide open and razor sharp, pores and sweat visible, warm light on one side and cool blue on the other. Photorealistic film still, no text."),
C2=("C1","Same shot a moment earlier: he is at the bottom of the deadlift, hips back, back flat, knees bent, both hands on the bar, the big plates resting on the floor, eyes ahead, about to pull."+Q),
A3=("A1","The same curly haired man in the same yellow t-shirt and headband, now sitting on a gym bench after training, holding a big plate of grilled chicken, rice and salad, looking at the food with huge delighted eyes and a funny wide open grin. From the waist up, facing the camera, same gym and light. Photorealistic film still, no text, no logos."))
ks=sys.argv[1:] or list(P)
with X(4) as p:
    for r in p.map(lambda k:edit(f"g/{P[k][0]}.jpg",P[k][1],f"g/{k}.jpg"),ks): print(r)
