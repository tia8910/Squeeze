import subprocess,sys; from tts import *; from concurrent.futures import ThreadPoolExecutor as X
L=[("a1","بتاكل قليل، ومش بتخِسّ؟ السِّر في أكلك!"),
("a2","ناس قالت إنها بتاكل قليل. ولما العُلما حسبوا أكلهم، طلعوا بياكلوا الضِّعف تقريبًا!"),
("b1","أول سِر: الزيت! معلقتين كبار في الطاسة، فيهم ميتين وأربعين سُعر."),
("b2","دي نقطة زيت بس!"),
("b3","احسب الزيت بالمعلقة، وما تصُبِّش من الإزازة."),
("c1","تاني سِر: الفراخ بتخسر مَيّه وهي بتستوي."),
("c2","يعني لو وزنتها مستوية، احسبها مستوية. مش نَيّة!"),
("d1","تالت سِر: التفاحة بتشبَّعك، وعصيرها لأ!"),
("d2","كُل الفاكهة، ما تشربهاش."),
("e1","رابع سِر: الأكل المتصنَّع، بيخليك تاكل خُمسميت سُعر زيادة في اليوم، من غير ما تحِس!"),
("e2","خلّي أغلب أكلك من مطبخ البيت."),
("f1","صوَّر أكلك، و Squeeze Fit هيحسبهولك!"),
("f2","Download Squeeze Fit، من Google Play.")]
b=left(); n=sum(len(t) for _,t in L); print("left",b,"chars",n)
if b<n: sys.exit("not enough credits")
def f(x): say(x[1],f"v/{x[0]}",.5); return x[0],hear(f"v/{x[0]}.mp3")
with X(3) as p:
    for r in p.map(f,L): print(*r)
m=len(L); i=" ".join(f"-i v/{k}.mp3" for k,_ in L); c="".join(f"[{j}:a]aresample=44100,apad=pad_dur=0.45[a{j}];" for j in range(m))+"".join(f"[a{j}]" for j in range(m))+f"concat=n={m}:v=0:a=1,loudnorm=I=-15"
subprocess.run(f'ffmpeg -v error -y {i} -filter_complex "{c}" -b:a 160k voice-diet.mp3',shell=True,check=True); print("left",left())
