/**
 * The site's style: the app's night palette, glass tiles and motion.
 *
 * Colours are the app's own (navy #081C45, night #050B18, blue #1768FF and #36A0FF, gold
 * #F5C55E kept for Pro and records). Everything that moves is CSS: the content security
 * policy allows no scripts, and people who ask for less motion get none.
 *
 * Inlined into every page; one file, no round trip, no unstyled flash.
 */
export const CSS = `
@property --p { syntax: '<number>'; inherits: false; initial-value: 0; }
@property --a { syntax: '<angle>'; inherits: false; initial-value: 0deg; }
:root{
  --night:#050b18; --navy:#081c45; --blue:#1768ff; --sky:#36a0ff; --gold:#f5c55e;
  --ink:#eef3ff; --soft:#a9b6d3; --mute:#6f7d9c; --line:rgba(140,170,255,.14);
  --glass:rgba(16,30,64,.55); --maxw:1180px;
}
*{box-sizing:border-box}
html{-webkit-text-size-adjust:100%;overflow-x:clip}
body{margin:0;overflow-x:clip;background:var(--night);color:var(--ink);font-family:Inter,-apple-system,BlinkMacSystemFont,"Segoe UI",Roboto,system-ui,sans-serif;line-height:1.55;letter-spacing:-.01em;overflow-x:hidden}
.wrap{max-width:var(--maxw);margin:0 auto;padding-left:24px;padding-right:24px}
a{color:inherit}

/* ambient orbs */
.sky{position:fixed;inset:0;z-index:-1;overflow:hidden;pointer-events:none}
.orb{position:absolute;border-radius:50%;filter:blur(80px);opacity:.55;animation:drift 18s ease-in-out infinite alternate}
.orb.o1{width:560px;height:560px;background:#1768ff;top:-180px;left:-120px}
.orb.o2{width:480px;height:480px;background:#36a0ff;top:30%;right:-200px;animation-duration:24s;opacity:.35}
.orb.o3{width:420px;height:420px;background:#0e3a8a;bottom:-160px;left:30%;animation-duration:30s}
@keyframes drift{to{transform:translate(80px,60px) scale(1.15)}}
.grain{position:absolute;inset:0;background-image:radial-gradient(rgba(255,255,255,.05) 1px,transparent 1px);background-size:3px 3px;opacity:.35}

/* header */
header{position:sticky;top:0;z-index:20;backdrop-filter:blur(14px);background:rgba(5,11,24,.6);border-bottom:1px solid var(--line)}
.bar{display:flex;align-items:center;justify-content:space-between;height:68px}
.brand{display:flex;align-items:center;gap:10px;text-decoration:none;font-weight:800;font-size:19px;letter-spacing:-.5px}
.brand img{width:40px;height:40px;object-fit:contain;display:block;filter:drop-shadow(0 0 14px rgba(54,160,255,.45))}
.brand i{color:var(--sky);font-style:normal}
nav{display:flex;gap:26px;align-items:center}
nav a{text-decoration:none;color:var(--soft);font-size:14px;font-weight:600}
nav a.pill{color:#fff;background:linear-gradient(135deg,var(--blue),#0e4bd8);padding:10px 18px;border-radius:999px;box-shadow:0 8px 24px rgba(23,104,255,.35)}

/* hero */
.hero{display:grid;grid-template-columns:1.05fr .95fr;gap:40px;align-items:center;padding-top:72px;padding-bottom:56px}
.eyebrow{display:inline-flex;align-items:center;gap:10px;font-size:12px;font-weight:700;letter-spacing:.24em;text-transform:uppercase;color:var(--sky);border:1px solid var(--line);background:var(--glass);padding:8px 14px;border-radius:999px}
.eyebrow .dot{width:8px;height:8px;border-radius:50%;background:#2ee59d;box-shadow:0 0 0 0 rgba(46,229,157,.6);animation:ping 2s infinite}
@keyframes ping{70%{box-shadow:0 0 0 10px rgba(46,229,157,0)}100%{box-shadow:0 0 0 0 rgba(46,229,157,0)}}
h1{font-size:clamp(40px,4.6vw,62px);line-height:.98;letter-spacing:-.055em;font-weight:900;margin:22px 0 0}
h1 .shine{background:linear-gradient(100deg,#fff 0%,#8fc2ff 30%,#36a0ff 50%,#8fc2ff 70%,#fff 100%);background-size:220% 100%;-webkit-background-clip:text;background-clip:text;color:transparent;animation:shine 6s linear infinite}
@keyframes shine{to{background-position:-220% 0}}
.lede{font-size:clamp(17px,2vw,20px);color:var(--soft);max-width:560px;margin:24px 0 0}
.cta{display:flex;gap:12px;flex-wrap:wrap;margin-top:32px}
.btn{display:inline-flex;align-items:center;gap:10px;padding:16px 26px;border-radius:16px;font-weight:800;font-size:15px;text-decoration:none;border:1px solid var(--line);position:relative;overflow:hidden}
.btn.primary{background:linear-gradient(135deg,var(--blue),#0e4bd8);border-color:transparent;box-shadow:0 14px 40px rgba(23,104,255,.45)}
.btn.primary::after{content:"";position:absolute;inset:0;background:linear-gradient(110deg,transparent 30%,rgba(255,255,255,.35) 50%,transparent 70%);transform:translateX(-100%);animation:sweep 3.2s ease-in-out infinite}
@keyframes sweep{60%,100%{transform:translateX(100%)}}
.btn.ghost{background:var(--glass);color:var(--ink)}
.trust{display:flex;gap:22px;margin-top:30px;color:var(--mute);font-size:13px;font-weight:600;flex-wrap:wrap}
.trust span::before{content:"✓ ";color:#2ee59d}

/* phone */
.stage{position:relative;height:620px;display:grid;place-items:center}
.halo{position:absolute;width:min(520px,92vw);aspect-ratio:1;border-radius:50%;background:conic-gradient(from var(--a),transparent 0 55%,rgba(54,160,255,.9) 75%,transparent 80%);animation:spin 7s linear infinite;-webkit-mask:radial-gradient(circle,transparent 69%,#000 70%,#000 71%,transparent 72%);mask:radial-gradient(circle,transparent 69%,#000 70%,#000 71%,transparent 72%)}
.halo::after{content:"";position:absolute;inset:0;border-radius:50%;border:1px solid rgba(140,170,255,.12)}
@keyframes spin{to{--a:360deg}}
.phone{position:relative;width:290px;height:590px;border-radius:46px;padding:12px;background:linear-gradient(160deg,#1b2a4d,#0a1328);box-shadow:0 40px 120px rgba(0,0,0,.6),0 0 0 1px rgba(160,190,255,.18),inset 0 0 0 1px rgba(255,255,255,.04);animation:float 7s ease-in-out infinite}
@keyframes float{50%{transform:translateY(-14px) rotate(-1deg)}}
.screen{height:100%;border-radius:36px;overflow:hidden;background:radial-gradient(120% 70% at 50% 0%,#0f2a66 0%,#050b18 60%);position:relative;padding:44px 20px 20px}
.notch{position:absolute;top:12px;left:50%;transform:translateX(-50%);width:90px;height:24px;border-radius:14px;background:#02060f}
.s-eyebrow{font-size:10px;letter-spacing:.22em;color:var(--sky);font-weight:800;text-align:center}
.ring{--p:0;width:178px;height:178px;margin:18px auto 0;border-radius:50%;display:grid;place-items:center;
  background:conic-gradient(var(--sky) calc(var(--p)*1%),rgba(255,255,255,.07) 0);animation:fill 4s cubic-bezier(.2,.8,.2,1) infinite;
  mask:radial-gradient(circle,transparent 60%,#000 61%)}
@keyframes fill{0%{--p:0}55%,100%{--p:74}}
.ringwrap{position:relative}
.ringval{position:absolute;inset:0;display:grid;place-items:center;text-align:center}
.ringval b{display:block;font-size:44px;font-weight:900;letter-spacing:-.04em;line-height:1}
.ringval small{font-size:11px;color:var(--soft);font-weight:700;letter-spacing:.1em}
.body{position:absolute;left:0;right:0;top:250px;height:150px;display:grid;place-items:center}
.body svg{height:150px;overflow:visible}
.scanline{position:absolute;left:30px;right:30px;height:2px;top:250px;background:linear-gradient(90deg,transparent,var(--sky),transparent);box-shadow:0 0 18px 4px rgba(54,160,255,.55);animation:scan 2.6s ease-in-out infinite alternate}
@keyframes scan{to{transform:translateY(148px)}}
.mini{position:absolute;left:16px;right:16px;bottom:18px;display:grid;grid-template-columns:repeat(3,1fr);gap:8px}
.mini div{background:rgba(255,255,255,.05);border:1px solid var(--line);border-radius:14px;padding:9px 8px;text-align:center}
.mini b{display:block;font-size:15px}
.mini span{font-size:9px;color:var(--soft);letter-spacing:.08em;font-weight:700}
.chip{position:absolute;background:rgba(10,22,48,.75);backdrop-filter:blur(10px);border:1px solid var(--line);border-radius:16px;padding:10px 14px;font-size:13px;font-weight:700;box-shadow:0 20px 50px rgba(0,0,0,.45);animation:bob 6s ease-in-out infinite}
.chip small{display:block;color:var(--soft);font-weight:600;font-size:11px}
.chip.c1{top:70px;left:max(0px,calc(50% - 250px))}
.chip.c2{top:250px;right:max(0px,calc(50% - 260px));animation-delay:-2s}
.chip.c3{bottom:70px;left:max(0px,calc(50% - 240px));animation-delay:-4s}
.chip.gold{border-color:rgba(245,197,94,.45);color:var(--gold)}
@keyframes bob{50%{transform:translateY(-10px)}}

/* marquee */
.marquee{border-top:1px solid var(--line);border-bottom:1px solid var(--line);background:rgba(8,20,48,.5);overflow:hidden;white-space:nowrap}
.track{display:inline-flex;gap:56px;padding:20px 0;animation:roll 32s linear infinite}
.track span{font-weight:800;font-size:17px;color:var(--soft)}
.track span b{color:#fff;font-size:22px;margin-right:8px}
@keyframes roll{to{transform:translateX(-50%)}}

/* sections */
section{padding-top:96px;padding-bottom:40px}
.kicker{font-size:12px;letter-spacing:.24em;text-transform:uppercase;color:var(--sky);font-weight:800}
h2{font-size:clamp(30px,4.4vw,52px);letter-spacing:-.045em;line-height:1.02;margin:12px 0 14px;font-weight:900}
.sub{color:var(--soft);max-width:620px;font-size:17px;margin:0 0 40px}

/* bento */
.bento{display:grid;grid-template-columns:repeat(6,1fr);grid-auto-rows:minmax(190px,auto);gap:16px}
.tile{position:relative;overflow:hidden;border-radius:28px;border:1px solid var(--line);background:linear-gradient(160deg,rgba(23,45,96,.55),rgba(8,16,36,.75));padding:26px;isolation:isolate}
.tile::before{content:"";position:absolute;inset:-1px;border-radius:inherit;padding:1px;background:conic-gradient(from var(--a),transparent 0 70%,rgba(54,160,255,.8),transparent);-webkit-mask:linear-gradient(#000 0 0) content-box,linear-gradient(#000 0 0);-webkit-mask-composite:xor;mask-composite:exclude;animation:spin 8s linear infinite;z-index:-1;opacity:.7}
.tile h3{margin:0 0 6px;font-size:21px;letter-spacing:-.03em}
.tile p{margin:0;color:var(--soft);font-size:14.5px;max-width:420px}
.t-scan{grid-column:span 4;grid-row:span 2}
.t-coach{grid-column:span 2;grid-row:span 2}
.t-phys{grid-column:span 2}
.t-meal{grid-column:span 2}
.t-rec{grid-column:span 2}
.t-priv{grid-column:span 6}

/* scan tile graphic: live trend */
.trend{position:absolute;left:26px;right:26px;bottom:24px;height:220px}
.trend svg{width:100%;height:100%;overflow:visible}
.trend .path{stroke-dasharray:900;stroke-dashoffset:900;animation:draw 5s ease-out infinite}
@keyframes draw{60%,100%{stroke-dashoffset:0}}
.trend .area{opacity:0;animation:area 5s ease-out infinite}
@keyframes area{40%{opacity:0}70%,100%{opacity:1}}
.pulse{animation:pr 1.6s ease-out infinite;transform-origin:center;transform-box:fill-box}
@keyframes pr{from{r:5;opacity:1}to{r:18;opacity:0}}
.big{font-size:64px;font-weight:900;letter-spacing:-.05em;line-height:1;margin-top:18px}
.big small{font-size:18px;color:#2ee59d;margin-left:10px;letter-spacing:0}

/* coach tile: rep counter */
.reps{margin:28px auto 0;width:170px;height:170px;border-radius:50%;display:grid;place-items:center;position:relative;background:radial-gradient(circle,rgba(23,104,255,.35),transparent 70%)}
.reps::before,.reps::after{content:"";position:absolute;inset:0;border-radius:50%;border:2px solid rgba(54,160,255,.6);animation:wave 2s ease-out infinite}
.reps::after{animation-delay:1s}
@keyframes wave{from{transform:scale(.7);opacity:1}to{transform:scale(1.25);opacity:0}}
.count{height:76px;overflow:hidden;font-size:72px;font-weight:900;letter-spacing:-.05em;line-height:76px}
.count div{animation:tick 10s steps(10) infinite}
@keyframes tick{to{transform:translateY(-760px)}}
.reps small{position:absolute;bottom:34px;font-size:11px;letter-spacing:.2em;color:var(--soft);font-weight:800}
.cue{margin-top:22px;text-align:center;font-weight:800;color:var(--sky);font-size:15px}
.cue span{display:inline-block;animation:cue 4s infinite}
@keyframes cue{0%,40%{opacity:1}50%,90%{opacity:.35}}
.eq{display:flex;gap:4px;justify-content:center;margin-top:12px;height:28px;align-items:flex-end}
.eq i{width:5px;border-radius:3px;background:var(--sky);animation:eq 1s ease-in-out infinite}
.eq i:nth-child(2){animation-delay:-.2s}.eq i:nth-child(3){animation-delay:-.5s}.eq i:nth-child(4){animation-delay:-.7s}.eq i:nth-child(5){animation-delay:-.3s}.eq i:nth-child(6){animation-delay:-.9s}.eq i:nth-child(7){animation-delay:-.1s}
@keyframes eq{0%,100%{height:6px}50%{height:28px}}

/* physique bars */
.bars{margin-top:18px;display:grid;gap:9px}
.bars div{display:grid;grid-template-columns:78px 1fr 34px;gap:10px;align-items:center;font-size:12.5px;color:var(--soft);font-weight:700}
.bars em{height:8px;border-radius:6px;background:rgba(255,255,255,.07);overflow:hidden;font-style:normal}
.bars em::after{content:"";display:block;height:100%;width:var(--w);border-radius:6px;background:linear-gradient(90deg,var(--blue),var(--sky));animation:grow 3.5s cubic-bezier(.2,.8,.2,1) infinite}
@keyframes grow{0%{width:0}50%,100%{width:var(--w)}}

/* meal rings */
.macros{display:flex;gap:16px;margin-top:18px}
.mac{--p:0;width:66px;height:66px;border-radius:50%;background:conic-gradient(var(--c) calc(var(--p)*1%),rgba(255,255,255,.08) 0);display:grid;place-items:center;mask:radial-gradient(circle,transparent 55%,#000 56%);animation:macfill 4s ease-out infinite}
.mac.m1{--c:#36a0ff;--t:82}.mac.m2{--c:#7fd3ff;--t:64}.mac.m3{--c:#2ee59d;--t:71}
@keyframes macfill{0%{--p:0}60%,100%{--p:var(--t)}}
.macl{display:flex;gap:16px;margin-top:8px;font-size:11px;color:var(--soft);font-weight:800;letter-spacing:.08em}
.macl span{width:66px;text-align:center}

/* record tile (gold = records) */
.t-rec{background:linear-gradient(160deg,rgba(80,58,10,.45),rgba(14,12,6,.8));border-color:rgba(245,197,94,.3)}
.t-rec .kick{color:var(--gold);font-size:11px;letter-spacing:.22em;font-weight:800}
.t-rec .lift{font-size:38px;font-weight:900;letter-spacing:-.04em;margin-top:10px;background:linear-gradient(100deg,#fff0b8,#f5c55e,#fff0b8);background-size:200% 100%;-webkit-background-clip:text;background-clip:text;color:transparent;animation:shine 4s linear infinite}
.spark{position:absolute;width:6px;height:6px;border-radius:50%;background:var(--gold);box-shadow:0 0 12px var(--gold);animation:sp 3s ease-in-out infinite}
.spark.s1{top:24px;right:40px}.spark.s2{top:70px;right:90px;animation-delay:-1s}.spark.s3{bottom:40px;right:30px;animation-delay:-2s}
@keyframes sp{0%,100%{transform:scale(0);opacity:0}50%{transform:scale(1.4);opacity:1}}

/* privacy tile */
.t-priv{display:grid;grid-template-columns:1.2fr 1fr;gap:30px;align-items:center;min-height:240px}
.vault{position:relative;height:200px;display:grid;place-items:center}
.vault .shield{width:110px;height:130px;position:relative;z-index:2}
.vault .orbit{position:absolute;width:220px;height:220px;border-radius:50%;border:1px dashed rgba(54,160,255,.35);animation:spinp 16s linear infinite}
.vault .orbit.b{width:300px;height:300px;animation-duration:26s;animation-direction:reverse;border-color:rgba(54,160,255,.18)}
.vault .orbit i{position:absolute;top:-6px;left:50%;width:12px;height:12px;border-radius:50%;background:var(--sky);box-shadow:0 0 16px var(--sky)}
@keyframes spinp{to{transform:rotate(360deg)}}
.zero{font-size:56px;font-weight:900;letter-spacing:-.05em;margin-top:14px}
.zero small{display:block;font-size:14px;color:var(--soft);letter-spacing:0;font-weight:600}

/* steps */
.steps{display:grid;grid-template-columns:repeat(3,1fr);gap:18px;position:relative}
.steps::before{content:"";position:absolute;top:34px;left:8%;right:8%;height:2px;background:linear-gradient(90deg,transparent,var(--line),transparent)}
.steps::after{content:"";position:absolute;top:30px;left:8%;width:10px;height:10px;border-radius:50%;background:var(--sky);box-shadow:0 0 18px var(--sky);animation:travel 5s ease-in-out infinite}
@keyframes travel{to{left:92%}}
.step{text-align:center;padding:0 10px}
.step .n{width:68px;height:68px;margin:0 auto 18px;border-radius:22px;display:grid;place-items:center;font-weight:900;font-size:22px;background:linear-gradient(160deg,#16306b,#0a1532);border:1px solid var(--line);position:relative;z-index:1}
.step h3{margin:0 0 6px;font-size:19px}
.step p{margin:0;color:var(--soft);font-size:14.5px}

/* accuracy */
.acc{display:grid;grid-template-columns:1fr 1fr;gap:40px;align-items:center}
.chart{display:grid;gap:14px}
.row{display:grid;grid-template-columns:150px 1fr 54px;gap:14px;align-items:center;font-size:14px;color:var(--soft);font-weight:700}
.row em{height:12px;border-radius:8px;background:rgba(255,255,255,.06);overflow:hidden;font-style:normal}
.row em::after{content:"";display:block;height:100%;width:var(--w);border-radius:8px;background:linear-gradient(90deg,#0e4bd8,var(--sky));animation:grow 4s cubic-bezier(.2,.8,.2,1) infinite}
.row.you{color:#fff}.row.you em::after{background:linear-gradient(90deg,var(--sky),#9fe0ff);box-shadow:0 0 16px rgba(54,160,255,.7)}
.row b{color:#fff;text-align:right}
.stat{display:grid;grid-template-columns:1fr 1fr;gap:16px}
.stat div{border:1px solid var(--line);background:var(--glass);border-radius:24px;padding:24px}
.stat b{display:block;font-size:46px;letter-spacing:-.05em;font-weight:900;line-height:1}
.stat span{color:var(--soft);font-size:14px}

/* pro */
.pro{border-radius:32px;padding:48px;position:relative;overflow:hidden;background:radial-gradient(120% 120% at 100% 0%,rgba(245,197,94,.22),transparent 50%),linear-gradient(160deg,#101d3e,#070d1d);border:1px solid rgba(245,197,94,.3);display:grid;grid-template-columns:1.2fr 1fr;gap:30px;align-items:center}
.pro .badge{display:inline-block;color:#1a1200;background:linear-gradient(135deg,#fff0b8,#f5c55e);padding:6px 14px;border-radius:999px;font-weight:900;font-size:12px;letter-spacing:.18em}
.pro ul{list-style:none;padding:0;margin:0;display:grid;gap:12px}
.pro li{display:flex;gap:12px;align-items:center;font-weight:700}
.pro li::before{content:"✓";width:24px;height:24px;flex:none;border-radius:8px;display:grid;place-items:center;font-size:13px;font-weight:900;color:#1a1200;background:linear-gradient(135deg,#fff0b8,#f5c55e);box-shadow:0 0 14px rgba(245,197,94,.4)}
.btn.gold{background:linear-gradient(135deg,#fff0b8,#f5c55e);color:#1a1200;border-color:transparent;box-shadow:0 14px 40px rgba(245,197,94,.3)}

/* final */
.final{text-align:center;padding-top:110px;padding-bottom:110px}
.final h2{font-size:clamp(36px,6vw,72px)}
footer{border-top:1px solid var(--line);padding:30px 0;color:var(--mute);font-size:14px}
footer .wrap{display:flex;justify-content:space-between;flex-wrap:wrap;gap:14px}
.cookie{position:fixed;left:16px;right:16px;bottom:16px;z-index:50;max-width:760px;margin:0 auto;display:flex;gap:18px;align-items:center;justify-content:space-between;flex-wrap:wrap;padding:18px 20px;border-radius:20px;background:rgba(10,22,48,.92);backdrop-filter:blur(14px);border:1px solid var(--line);box-shadow:0 20px 60px rgba(0,0,0,.55)}
.cookie p{margin:0;flex:1 1 320px;color:var(--soft);font-size:14px}
.cookie p a{color:var(--sky)}
.cookie div{display:flex;gap:10px}
.cookie .btn{padding:11px 20px;font-size:14px;cursor:pointer;font-family:inherit;color:var(--ink)}
footer .listed{margin-top:22px;display:flex;gap:14px;flex-wrap:wrap;align-items:center}
footer .listed a{margin:0}
footer .listed img{display:block}
footer a{color:var(--mute);text-decoration:none;margin-right:18px}


/* official Google Play badge: black, light border, the real Play logo and wordmark */
.gp{position:relative;display:inline-flex;align-items:flex-end;height:60px;padding:0 18px 9px;border-radius:12px;background:#000;border:1px solid #a6a6a6;text-decoration:none;box-shadow:0 14px 40px rgba(0,0,0,.45);transition:transform .2s}
.gp:hover{transform:translateY(-2px)}
.gp svg{height:30px;width:auto;display:block}
.gp span{position:absolute;top:8px;left:calc(18px + 30px*0.63);font-size:10.5px;font-weight:600;letter-spacing:.06em;color:#fff}
/* video phone */
.screen.video{padding:0;background:#000}
.screen.video video{width:100%;height:100%;object-fit:cover;display:block}
.screen.video .scanline{top:120px;left:24px;right:24px}
/* coach */
.coach{display:grid;grid-template-columns:.9fr 1.1fr;gap:48px;align-items:center}
.coachframe{position:relative;border-radius:32px;overflow:hidden;aspect-ratio:9/16;max-height:640px;justify-self:center;width:100%;max-width:360px;border:1px solid var(--line);box-shadow:0 40px 120px rgba(0,0,0,.55)}
.coachframe video{width:100%;height:100%;object-fit:cover;display:block}
.coachframe::after{content:"";position:absolute;inset:0;background:linear-gradient(180deg,transparent 60%,rgba(5,11,24,.85))}
.coachframe .tag{position:absolute;left:18px;bottom:18px;z-index:2;font-weight:800}
.coachframe .tag small{display:block;color:var(--soft);font-weight:600;font-size:13px}
.poses{display:grid;grid-template-columns:repeat(4,1fr);gap:12px;margin-top:28px}
.poses figure{margin:0;border-radius:18px;overflow:hidden;border:1px solid var(--line);aspect-ratio:9/14;position:relative;background:#000}
.poses video{width:100%;height:100%;object-fit:cover;display:block}
.poses figcaption{position:absolute;left:0;right:0;bottom:0;padding:8px;font-size:11px;font-weight:800;letter-spacing:.08em;text-transform:uppercase;background:linear-gradient(transparent,rgba(5,11,24,.9))}
/* screens strip */
.screens{overflow:hidden;mask:linear-gradient(90deg,transparent,#000 8%,#000 92%,transparent);-webkit-mask:linear-gradient(90deg,transparent,#000 8%,#000 92%,transparent)}
.strip{display:flex;gap:22px;width:max-content;animation:roll 48s linear infinite;padding:10px 0 30px}
.screens:hover .strip{animation-play-state:paused}
.strip img{width:250px;height:auto;border-radius:26px;border:1px solid var(--line);box-shadow:0 30px 80px rgba(0,0,0,.5);display:block;transition:transform .3s}
.strip img:hover{transform:translateY(-8px) scale(1.02)}
.demo{margin:0;position:relative;width:240px;flex:none;border-radius:24px;overflow:hidden;border:1px solid var(--line);background:#0a1430;box-shadow:0 30px 80px rgba(0,0,0,.5)}
.demo img{display:block;width:240px;height:340px;object-fit:cover}
.demo img.b{position:absolute;top:0;left:0;animation:swap 2.4s ease-in-out infinite}
.demo:nth-child(odd) img.b{animation-delay:-1.2s}
@keyframes swap{0%,40%{opacity:0}50%,90%{opacity:1}100%{opacity:0}}
.demo figcaption{padding:12px 14px;font-weight:800;font-size:14px}
/* 360 video in steps */
.turn{display:grid;grid-template-columns:1fr 280px;gap:40px;align-items:center}
.turn video{width:100%;border-radius:28px;border:1px solid var(--line);display:block;box-shadow:0 30px 90px rgba(0,0,0,.5)}

/* hero logo */
.mark{width:84px;height:84px;object-fit:contain;display:block;margin-bottom:18px;filter:drop-shadow(0 0 24px rgba(54,160,255,.55));animation:float 7s ease-in-out infinite}
.final .mark{margin:0 auto 18px;width:110px;height:110px}
/* the other pages: policy, terms, accuracy and 404 */
.hero.solo{display:block;text-align:center}
.prose{max-width:760px;padding-top:56px;padding-bottom:40px}
.prose.wide{max-width:920px}
.prose h2{font-size:24px;letter-spacing:-.02em;margin:40px 0 10px;line-height:1.2}
.prose p,.prose li{color:var(--soft);font-size:15.5px}
.prose ul{padding-left:20px}.prose li{margin-bottom:8px}
.prose strong{color:var(--ink)}
.prose a{color:var(--sky)}
h1.page{font-size:clamp(34px,5vw,52px);letter-spacing:-.045em;line-height:1.05;margin:0 0 8px}
.updated{color:var(--mute);font-size:14px}
code.perm{background:rgba(255,255,255,.06);border:1px solid var(--line);border-radius:7px;padding:2px 7px;font-size:13px;font-family:ui-monospace,SFMono-Regular,Menlo,monospace;color:var(--ink)}
.table{overflow-x:auto;border:1px solid var(--line);border-radius:18px;background:var(--glass)}
table{border-collapse:collapse;width:100%;min-width:560px;font-size:14px}
th,td{text-align:left;padding:13px 15px;border-bottom:1px solid var(--line);vertical-align:top}
thead th{color:var(--mute);font-weight:700}
tbody th{color:var(--ink);font-weight:700}
td{color:var(--soft)}
tbody tr:last-child th,tbody tr:last-child td{border-bottom:0}
.faq details{border-bottom:1px solid var(--line);padding:18px 0}
.faq summary{cursor:pointer;font-weight:800;font-size:18px;list-style:none;display:flex;justify-content:space-between;gap:16px}
.faq summary::-webkit-details-marker{display:none}
.faq summary::after{content:"+";color:var(--sky);font-size:24px;line-height:1;transition:transform .2s}
.faq details[open] summary::after{transform:rotate(45deg)}
.faq p{color:var(--soft);margin:10px 0 0;max-width:760px}
.btn:focus-visible,.gp:focus-visible,.faq summary:focus-visible,nav a:focus-visible{outline:3px solid var(--sky);outline-offset:3px}

@media (max-width:960px){.coach,.turn{grid-template-columns:1fr}.poses{grid-template-columns:repeat(2,1fr)}.turn video{max-width:300px;margin:0 auto}.strip img{width:200px}}
@media (prefers-reduced-motion:reduce){.strip{animation:none}}

@media (max-width:960px){
  .hero{grid-template-columns:1fr;text-align:center;padding-top:44px}
  .hero .mark{margin-left:auto;margin-right:auto}
  .hero .cta,.trust{justify-content:center}.lede{margin-left:auto;margin-right:auto}
  .stage{height:560px}
  .bento{grid-template-columns:1fr 1fr}
  .t-scan,.t-priv{grid-column:span 2}.t-coach{grid-column:span 2;grid-row:span 1}
  .t-phys,.t-meal,.t-rec{grid-column:span 2}
  .t-priv,.acc,.pro{grid-template-columns:1fr}
  .steps{grid-template-columns:1fr;gap:34px}.steps::before,.steps::after{display:none}
  nav a.hide{display:none}
}
@media (max-width:520px){
  .row{grid-template-columns:112px 1fr 44px;font-size:12.5px}
  .pro{padding:28px}
  .t-scan{min-height:0}
  .trend{position:relative;left:auto;right:auto;bottom:auto;height:170px;margin-top:18px}
  .big{font-size:52px}.big small{display:block;margin:8px 0 0}
  h1{font-size:40px}
}
@media (prefers-reduced-motion:reduce){*{animation:none!important}}
`;
