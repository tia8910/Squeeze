from vid import *
P="""The man looks at someone standing in front of him and shouts angrily in Egyptian Arabic, clearly and with exact lip sync, mouth fully visible the whole time: "وإنتَ مالَك إنتَ؟ هَتعَلِّمنا البِنش؟!" He starts speaking right away, says only these words once, with a tiny pause between the two questions, then closes his mouth and glares. He points with his finger low, never covering his face. Medium close up of face and chest, camera steady. Same man, same clothes, same dark gym with blue light. Realistic cinematic film, natural skin. No music, no subtitles, no text."""
r=start("fr_sf.jpg",P,4,"grok-imagine-video-1.5-lite"); print(r)
if r.get("request_id"): print(wait(r["request_id"],"lip1.mp4",95))
