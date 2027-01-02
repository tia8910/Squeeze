import e2rec as R, json, subprocess, sys
from concurrent.futures import ThreadPoolExecutor as X
M,Y,S=R.M,R.Y,R.S
F="B1W8tTuESCJzhOnd15nC"; O="t8EGFjGmP3ZMlNCBaG5W"; SH="kaxL7RQyhYxJW7liaRLq"; MI="PmRaqkJ2uk3Y9jrp9UjJ"; K="68MRVrnQAt8vLbu0FCzw"
SC=dict(
s0=[(S,"[shouting to the crowd, laughing, mocking] تَعالوا شوفوا! بِتاع النَّضافة هَيشيل مِيّة وسِتّين كيلو!"),
 (S,"[suddenly serious, close, threatening, low] لَو ما شِلتوش... ما أَشوفش وِشَّك هِنا تاني."),
 (Y,"[very calm, confident, staring, quiet] ولَو شِلتُه؟"),
 (S,"[bursts out laughing, loud, showing off] أَقولَّك يا كوتش! قُدّام الناس دي كُلّها!")],
s0b=[(M,"[from behind the crowd, deep, commanding, slow] قولها... يا سيف."),(S,"[humiliated, swallowing his pride, through clenched teeth, barely audible] يا... كوتش.")],
s1=[(M,"[controlled rage, voice shaking with anger] زياد كان بِيِتخِنِق! وإنتَ... بِتِضحَك؟!"),(M,"[cold, final, disappointed, one breath] شُكرًا يا سيف لِحَدّ هِنا."),
 (M,"[exhales, then warm, fatherly, proud] مِن بُكرَه، إنتَ مَكانُه. الناس دي... أَمانة في رَقَبتَك."),(Y,"[sudden worry, soft] خير؟"),
 (M,"[heavy sigh, troubled, low] صاحِب الـ gym."),(M,"[reading slowly, shocked] آخِر الشَّهر... أَقَلّ مُدَرِّب في المَبيعات... هَيِمشي.")],
s2=[(SH,"[slow, smooth, smirking, enjoying himself, chuckles] ما تِتعِبش نَفسَك. إحنا عارفين... مين اللي هَيِمشي.")],
s3=[(MI,"[whispering to a friend, nervous] دَه هَيِأذي نَفسُه!"),(SH,"[bored, heartless, shrugging] سيبُه. لَمّا ضَهرُه يِوجَعُه... هَييجي يِحجِز.")],
s3b=[(SH,"[grabs his arm, dangerous, low, slow threat] لَو رُحت لُه... يِبقى إنتَ ضِدّي أنا.")],
s3c=[(Y,"[gentle, caring, reassuring coach] خَفِّف الوَزن شِوَيّة، ورَكِّز مَعايا.")],
x1=[(Y,"[friendly patient coach, clear, natural, warm] واحِد! اِفتَح رِجلَك عَلى عَرض كِتافَك، وصَوابعَك لِبَرَّه شِوَيّة.")],
x2=[(Y,"[friendly patient coach, clear, natural, warm] اِتنين! خُد نَفَس، وشِدّ بَطنَك، واِفرِد ضَهرَك.")],
x3=[(Y,"[friendly patient coach, clear, natural, warm] تَلاتة! اِنزِل بِالرّاحة، زَيّ ما تِكون هَتُقعُد عَلى كُرسي.")],
x4=[(Y,"[friendly patient coach, clear, natural, warm] أَربَعة! رُكبِتَك تِمشي مَعَ صَوابِع رِجلَك، ما تُدخُلش لِجُوَّه.")],
x5=[(Y,"[friendly patient coach, clear, natural, warm] خَمسة! كَعبَك عَلى الأَرض. لَو بِيِترِفِع، حُطّ طارة صُغَيَّرة تَحت كُلّ كَعب.")],
s3d=[(O,"[amazed, happy, relieved laugh] إيه دَه؟! ضَهري مِش واجِعني!"),(Y,"[smiling, warm] كِدَه بَسّ! والوَزن ييجي بَعدين.")],
s4=[(M,"[honest, a little embarrassed] شادي مِش عاوزَك مَعاه في الـ shift. تاخُد سِتّة الصُّبح؟"),(Y,"[surprised, a bit worried] بَسّ الصُّبح مَفيش ناس كِتير."),
 (M,"[leans in, warm, smiling, believing in him] أَحسَن! هَتِعرَف تِرَكِّز مَعَ كُلّ واحِد فيهُم.")],
s4b=[(MI,"[bursting with laughter, teasing loudly] سِتّة الصُّبح؟! [laughs] دَه هَيِدَرَّب الـ dumbbells!")],
s5=[(O,"[cheerful, energetic, calling out] صَباح الفُلّ يا كوتش! جِبتِلَك صُحابي.")],
s5b=[(F,"[shy, embarrassed, hesitating] أنا كُنت مَعَ الكوتش... شّادي. وعاوِز أَكَمِّل مَعاك.")],
s5c=[(SH,"[very quiet, cold, menacing, slow] بَقى... بِتاخُد ناسي يا ياسين؟")])
def f(a):
    k,n=a; st=(.35,.5)[n]
    b=json.dumps({"model_id":"eleven_v4","language_code":"ar","settings":{"stability":st},"inputs":[{"voice_id":v,"text":t} for v,t in SC[k]]}).encode()
    a=R.post("https://api.elevenlabs.io/v1/text-to-dialogue?output_format=mp3_44100_128",b,{**R.H,"Content-Type":"application/json"}); o=f"e4/{k}_{n}"; open(o+".mp3","wb").write(a)
    d=json.loads(subprocess.run(["curl","-s","-m","60","https://api.elevenlabs.io/v1/speech-to-text","-H","xi-api-key: set-by-proxy","--form-string","model_id=scribe_v2","--form-string","language_code=ar","-F",f"file=@{o}.mp3"],capture_output=True,text=True).stdout)
    json.dump([w for w in d["words"] if w["type"]=="word"],open(o+".json","w"),ensure_ascii=False); return k,n,round(len(a)/16000,1),d.get("text")
if __name__=="__main__":
    with X(2) as p:
        for r in p.map(f,[(k,n) for k in(sys.argv[1:] or SC) for n in(0,1)]): print(*r,flush=True)
