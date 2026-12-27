/**
 * The site's style: the app's night palette and its own two faces, Outfit and Inter, served from
 * here (SIL OFL, third_party/).
 *
 * Colours are the app's own (navy #081C45, night #050B18, blue #1768FF and #36A0FF, gold
 * #F5C55E kept for Pro and records). The page reads in full with no script; static/motion.js
 * draws the hologram and the things to play with, and adds .live to the root when it runs.
 *
 * Inlined into every page; one file, no round trip, no unstyled flash.
 */
export const CSS = `
@font-face{font-family:Outfit;src:url(/static/outfit.woff2) format("woff2");font-weight:100 900;font-display:swap}
@font-face{font-family:Inter;src:url(/static/inter.woff2) format("woff2");font-weight:100 900;font-display:swap}
:root{
  --night:#050b18; --navy:#081c45; --blue:#1768ff; --sky:#36a0ff; --ice:#9ccbff; --gold:#f5c55e;
  --ink:#eef3ff; --soft:#b4c2de; --mute:#8d9cbc; --line:rgba(156,203,255,.16);
  --glass:rgba(16,34,78,.6); --maxw:1180px; --side:max(5vw,20px); --pop:cubic-bezier(.3,1.5,.5,1); --glide:cubic-bezier(.22,.9,.24,1);
}
*{box-sizing:border-box;min-width:0}
html{-webkit-text-size-adjust:100%;overflow-x:clip;scroll-behavior:smooth;scroll-padding-top:68px;color-scheme:dark}
body{margin:0;overflow-x:clip;background:var(--night);color:var(--ink);font:17px/1.55 Inter,-apple-system,BlinkMacSystemFont,"Segoe UI",Roboto,system-ui,sans-serif}
h1,h2,h3,.figure{font-family:Outfit,Inter,system-ui,sans-serif;font-weight:600;letter-spacing:-.025em;line-height:1.02;text-wrap:balance}
.wrap{max-width:var(--maxw);margin:0 auto;padding-left:24px;padding-right:24px}
a{color:inherit}canvas{display:block}button{font:inherit;color:inherit;cursor:pointer;touch-action:manipulation}
.sr{position:absolute;width:1px;height:1px;overflow:hidden;clip-path:inset(50%)}

/* header */
header{position:sticky;top:0;z-index:20;background:#050b18eb}
.bar{display:flex;align-items:center;justify-content:space-between;height:68px}
.brand{display:flex;align-items:center;gap:10px;text-decoration:none;font:600 20px Outfit,sans-serif;letter-spacing:-.02em}
.brand img{width:40px;height:40px;object-fit:contain;display:block}
.brand i{color:var(--sky);font-style:normal}
nav{display:flex;gap:26px;align-items:center}
nav a,.sound{text-decoration:none;color:var(--soft);font-size:15px;font-weight:600}
nav a:hover,.sound:hover{color:#fff}
nav a.pill{color:#fff;background:var(--blue);padding:11px 20px;border-radius:22px;transition:transform .35s var(--pop)}
nav a.pill:active,.btn:active{transform:scale(.95)}
.sound{display:flex;gap:7px;align-items:center;min-height:44px;background:none;border:0;padding:0}
.sound[hidden]{display:none}.sound svg{width:22px}.sound .on{display:none}.sound[aria-pressed=true]{color:#fff}.sound[aria-pressed=true] .on{display:inline}.sound[aria-pressed=true] .off{display:none}

/* shared */
.head{max-width:760px;margin:0 auto;text-align:center;padding:0 var(--side)}
main h2{font-size:clamp(34px,5vw,64px);margin:0}
.say{color:var(--soft);font-size:clamp(17px,1.6vw,20px);margin:18px 0 0;max-width:56ch;text-wrap:pretty}
.head .say{margin-inline:auto}
.note{font-size:14px;color:var(--mute);margin:18px 0 0;max-width:60ch}
.in2{max-width:1240px;margin:0 auto;padding:0 var(--side);display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:clamp(32px,6vw,96px);align-items:center}
.figure{font-size:clamp(76px,10vw,140px);font-variant-numeric:tabular-nums}
.figure small{font-size:.36em;color:var(--ice);margin-left:.08em}
.btn{display:inline-flex;align-items:center;justify-content:center;gap:10px;min-height:56px;padding:0 30px;border-radius:28px;font-weight:700;font-size:16px;text-decoration:none;border:0;background:#fff;color:#0b1b3f;transition:transform .35s var(--pop)}
.btn.primary{background:var(--blue);color:#fff}
.btn.ghost{background:var(--navy);color:var(--ink)}
.cta{display:flex;gap:22px;flex-wrap:wrap;align-items:center;margin-top:32px}
.more{font-weight:600;color:var(--ice);text-underline-offset:6px;padding:12px 0}
.lede{font-size:clamp(17px,2vw,20px);color:var(--soft);max-width:560px;margin:24px 0 0}
.mark{width:84px;height:84px;object-fit:contain;display:block;margin-bottom:18px}

/* the journey: he stays, the words go by */
.journey{position:relative;margin-top:-68px;display:grid;grid-template-columns:minmax(0,1fr) minmax(0,1fr);max-width:1400px;margin-inline:auto}
.stick{grid-column:2;grid-row:1;position:sticky;top:0;height:100vh;height:100svh}
.stick canvas{position:absolute;inset:0;width:100%;height:100%;touch-action:pan-y;cursor:grab}
.stick .cut{position:absolute;inset:8% 0 0;width:100%;height:86%;object-fit:contain}
.ready .cut{visibility:hidden}
.chapters{grid-column:1;grid-row:1;padding-left:var(--side)}
.chapter{min-height:100vh;display:flex;flex-direction:column;justify-content:center;padding:80px 0}
.chapter h1{font-size:clamp(44px,6vw,84px);margin:0;letter-spacing:-.035em}
.chapter p{color:var(--soft);font-size:clamp(18px,1.7vw,22px);margin:22px 0 0;max-width:44ch;text-wrap:pretty}
.chapter .figure{margin-top:18px;font-size:clamp(96px,14vw,200px);letter-spacing:-.05em;line-height:.95}

/* the road */
.road{background:var(--navy);padding:clamp(56px,8vw,120px) 0}
.holdroad{height:min(680px,84vh)}.holdroad canvas{width:100%;height:100%;touch-action:pan-y;cursor:grab}
.reading{display:flex;align-items:flex-end;justify-content:space-between;gap:16px;margin-top:34px}
#roaddate{font:600 clamp(18px,2vw,24px) Outfit,sans-serif;color:var(--ice);padding-bottom:.7em;text-align:right}
.dial{display:block;margin-top:6px}
.dial input{-webkit-appearance:none;appearance:none;width:100%;height:56px;margin:0;background:none;cursor:ew-resize;--v:39%}
.dial input::-webkit-slider-runnable-track{height:56px;background:linear-gradient(90deg,var(--sky) var(--v),#ffffff4d var(--v));-webkit-mask:repeating-linear-gradient(90deg,#000 0 3px,#0000 3px 13px) center/100% 26px no-repeat;border-radius:2px}
.dial input::-moz-range-track{height:26px;background:repeating-linear-gradient(90deg,#9ccbff 0 3px,#0000 3px 13px)}
.dial input::-webkit-slider-thumb{-webkit-appearance:none;width:13px;height:56px;background:#fff}
.dial input::-moz-range-thumb{width:8px;height:54px;border:0;border-radius:4px;background:#fff}
.marks{display:flex;justify-content:space-between;color:var(--soft);font-size:15px}

/* the bar */
.train{position:relative;overflow:hidden;padding:clamp(72px,9vw,140px) 0;text-align:center;transition:background .5s}
#burst{position:absolute;inset:0;width:100%;height:100%;pointer-events:none;z-index:2}
#bar{width:100%;height:clamp(130px,19vw,250px);margin:clamp(28px,4vw,56px) 0 10px}
.load{display:flex;align-items:center;justify-content:center;gap:clamp(8px,4vw,48px)}
.load .figure{min-width:2.6em;transition:color .4s}
.load button{flex:none;width:64px;height:64px;border-radius:50%;border:0;background:var(--navy);font:500 36px/1 Outfit,sans-serif;transition:transform .35s var(--pop),background .2s}
.load button:hover{background:#0e2b66}.load button:active{transform:scale(.88)}
#lift{margin-top:22px;min-width:220px}
#said{color:var(--soft);margin:18px 20px 0;min-height:1.6em}
.train.gold{background:#2a1c02}.gold .load .figure,.train.gold #said{color:var(--gold)}

/* the coach, edge to edge */
.coachband{position:relative;min-height:min(900px,100vh);display:grid;align-items:end;overflow:hidden}
.coachband video{position:absolute;right:0;top:0;width:62%;height:100%;object-fit:cover;object-position:50% 0}
.coachband:before{content:"";position:absolute;inset:0;z-index:1;background:linear-gradient(90deg,var(--night) 38%,#050b1800 68%),linear-gradient(#050b18,#050b1800 16%,#050b1800 78%,#050b18)}
.over{position:relative;z-index:2;padding:0 var(--side) clamp(64px,10vh,130px);max-width:720px;margin-left:max(0px,calc((100vw - 1240px)/2))}
.over p{color:var(--soft);font-size:clamp(17px,1.6vw,20px);margin:18px 0 0;max-width:46ch}

/* the moves */
.moves{padding:clamp(40px,6vw,90px) 0 clamp(64px,8vw,120px)}
.reel{display:flex;gap:18px;overflow-x:auto;scroll-snap-type:x mandatory;padding:44px var(--side) 12px;scrollbar-width:thin;scrollbar-color:#24407c transparent}
@media(min-width:1180px){.reel{justify-content:safe center}}
.reel figure{position:relative;flex:none;width:min(228px,62vw);margin:0;scroll-snap-align:center;border-radius:28px;overflow:hidden;background:var(--navy)}
.reel img,.reel video{display:block;width:100%;height:auto;aspect-ratio:12/17;object-fit:cover}
.reel .b{position:absolute;top:0;left:0;animation:swap 2.6s ease-in-out infinite}
.reel figure:nth-child(even) .b{animation-delay:-1.3s}
@keyframes swap{0%,40%{opacity:0}52%,90%{opacity:1}to{opacity:0}}
.reel figcaption{padding:14px 18px 18px;font:600 19px Outfit,sans-serif}

/* fuel */
.fuel{background:var(--blue);padding:clamp(64px,8vw,120px) 0}
.fuel .say{color:#e4eeff}
.meals{list-style:none;margin:30px 0 0;padding:0}
.meals button{display:grid;grid-template-columns:minmax(0,1fr) auto 32px;gap:14px;align-items:center;width:100%;min-height:62px;padding:0;background:none;border:0;border-bottom:1px solid #ffffff47;text-align:left}
.meals b{font-weight:600}.meals span{font:600 18px Outfit,sans-serif;color:#e4eeff}
.meals i{width:32px;height:32px;border-radius:50%;border:2px solid #ffffffb3;display:grid;place-items:center;transition:.35s var(--pop)}
.meals svg{width:18px;color:var(--blue);opacity:0;transition:opacity .2s}
.meals [aria-pressed=true] i{background:#fff;border-color:#fff;transform:scale(1.08)}.meals [aria-pressed=true] svg{opacity:1}
.fuel dl{display:flex;gap:clamp(20px,4vw,48px);margin:26px 0 0}.fuel dt{font-size:15px;color:#e4eeff}.fuel dd{margin:0;font:600 clamp(26px,3vw,36px) Outfit,sans-serif;font-variant-numeric:tabular-nums}
.glass{height:min(600px,78vh)}.glass canvas{width:100%;height:100%}

/* honest: ink on ice */
.honest{background:#e6f0ff;color:#081c45;padding:clamp(64px,8vw,120px) 0}
.honest .say{color:#28406f}.honest .note{color:#40557f}.honest a{color:#0e4bd8;font-weight:600}
.bars{list-style:none;margin:0;padding:0;display:grid;gap:15px}
.bars li{display:grid;grid-template-columns:minmax(0,1fr) auto;gap:5px 12px;font-size:15px;color:#28406f}
.bars i{grid-column:1/3;grid-row:2;height:14px;border-radius:7px;background:#9db4dc;width:var(--w)}
.bars b{font:600 18px Outfit,sans-serif;color:#081c45}
.bars .ours{font-weight:600;color:#081c45}.bars .ours i{background:var(--blue)}
.live .bars i{transform:scaleX(0);transform-origin:left;transition:transform 1.1s var(--glide)}
.live .bars.in i{transform:none}
.bars li:nth-child(2) i{transition-delay:.07s}.bars li:nth-child(3) i{transition-delay:.14s}.bars li:nth-child(4) i{transition-delay:.21s}.bars li:nth-child(5) i{transition-delay:.28s}.bars li:nth-child(6) i{transition-delay:.35s}.bars li:nth-child(7) i{transition-delay:.42s}.bars li:nth-child(8) i{transition-delay:.49s}

/* zero */
.private{display:grid;justify-items:center;text-align:center;padding:clamp(56px,7vw,110px) var(--side)}
#zero{width:100%;height:clamp(320px,52vw,600px)}
.private .say{margin-inline:auto}

/* pro: the one gold field */
.prosec{background:var(--gold);color:#2a1c02;padding:clamp(60px,7vw,110px) 0}
.prosec .say{color:#4d3606}.prosec .btn{background:#2a1c02;color:#fff;margin-top:28px}
.prosec ul{list-style:none;margin:0;padding:0}
.prosec li{font:600 clamp(20px,2.2vw,28px)/1.2 Outfit,sans-serif;padding:16px 0;border-bottom:1px solid #2a1c0240}
.prosec li:last-child{border:0}

#faq{padding-top:clamp(64px,8vw,120px);padding-bottom:30px}
.final{display:grid;justify-items:center;text-align:center;padding:clamp(70px,9vw,140px) var(--side)}
.final img{object-fit:contain}.final .say{margin-bottom:30px}
footer{padding:30px 0;color:var(--mute);font-size:14px}
footer .wrap{display:flex;justify-content:space-between;flex-wrap:wrap;gap:14px}
.cookie{position:fixed;left:16px;right:16px;bottom:16px;z-index:50;max-width:760px;margin:0 auto;display:flex;gap:18px;align-items:center;justify-content:space-between;flex-wrap:wrap;padding:18px 20px;border-radius:20px;background:#0b1e47;border:1px solid var(--line);box-shadow:0 20px 60px rgba(0,0,0,.55)}
.cookie p{margin:0;flex:1 1 320px;color:var(--soft);font-size:14px}
.cookie p a{color:var(--sky)}
.cookie div{display:flex;gap:10px}
.cookie .btn{min-height:44px;padding:0 20px;font-size:14px}
.cookie .btn.primary{color:#fff}
footer .listed{margin-top:22px;display:flex;gap:14px;flex-wrap:wrap;align-items:center}
footer .listed a{margin:0}
footer .listed img{display:block}
footer a{color:var(--mute);text-decoration:none;margin-inline-end:18px}

/* official Google Play badge: black, light border, the real Play logo and wordmark */
.gp{position:relative;display:inline-flex;align-items:flex-end;height:60px;padding:0 18px 9px;border-radius:12px;background:#000;border:1px solid #a6a6a6;text-decoration:none;box-shadow:0 14px 40px rgba(0,0,0,.45);transition:transform .2s}
.gp:hover{transform:translateY(-2px)}
.gp svg{height:30px;width:auto;display:block}
.gp span{position:absolute;top:8px;left:calc(18px + 30px*0.63);font-size:10.5px;font-weight:600;letter-spacing:.06em;color:#fff}
/* the other pages: policy, terms, accuracy and 404 */
.hero.solo{display:block;text-align:center;padding-top:96px;padding-bottom:96px}
.hero.solo .mark{margin-inline:auto}.hero.solo .cta{justify-content:center}.hero.solo .lede{margin-inline:auto}
main.wrap h2,.prose h2{font-size:26px}
.prose{max-width:760px;padding-top:56px;padding-bottom:40px}
.prose.wide{max-width:920px}
.prose h2{font-size:24px;letter-spacing:-.02em;margin:40px 0 10px;line-height:1.2}
.prose p,.prose li{color:var(--soft);font-size:15.5px}
.prose ul{padding:0;padding-inline-start:20px}.prose li{margin-bottom:8px}
.prose strong{color:var(--ink)}
.prose a{color:var(--sky)}
h1.page{font-size:clamp(34px,5vw,52px);letter-spacing:-.03em;line-height:1.05;margin:0 0 8px}
.updated{color:var(--mute);font-size:14px}
code.perm{background:rgba(255,255,255,.06);border:1px solid var(--line);border-radius:7px;padding:2px 7px;font-size:13px;font-family:ui-monospace,SFMono-Regular,Menlo,monospace;color:var(--ink)}
.table{overflow-x:auto;border:1px solid var(--line);border-radius:18px;background:var(--glass)}
table{border-collapse:collapse;width:100%;min-width:560px;font-size:14px}
.table.pair table{min-width:0;width:100%}
th,td{text-align:start;padding:13px 15px;border-bottom:1px solid var(--line);vertical-align:top}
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
.btn:focus-visible,.gp:focus-visible,.faq summary:focus-visible,nav a:focus-visible,button:focus-visible,.more:focus-visible,.dial input:focus-visible,.reel:focus-visible{outline:3px solid var(--ice);outline-offset:4px}

/* Arabic pages: right to left, the app's Arabic face, and no letter spacing, which would break the joins */
@font-face{font-family:Readex;src:url(/static/readex-ar.woff2) format("woff2");font-weight:160 700;font-display:swap;unicode-range:U+0600-06FF,U+200C-200F}
[dir=rtl] body,[dir=rtl] h1,[dir=rtl] h2,[dir=rtl] .links b{font-family:Readex,Inter,"Segoe UI",Tahoma,system-ui,sans-serif;letter-spacing:0}
[dir=rtl] h1.page,[dir=rtl] .prose h2{line-height:1.35;letter-spacing:0}
[dir=rtl] .prose p,[dir=rtl] .prose li{line-height:1.85}
[dir=rtl] .gp,[dir=rtl] .brand,[dir=rtl] .src li{direction:ltr}
[dir=rtl] .src{padding:0;list-style:none}[dir=rtl] .src li{text-align:left}

/* free tools and guides */
.free{padding-top:clamp(64px,8vw,120px)}
.links,.prose .links{list-style:none;margin:26px 0 0;padding:0;display:grid;grid-template-columns:repeat(auto-fit,minmax(min(300px,100%),1fr));column-gap:48px}
.links li,.prose .links li{margin:0;border-bottom:1px solid var(--line)}
.links a{display:block;padding:18px 0;text-decoration:none}
.links b{display:block;font:600 21px/1.2 Outfit,sans-serif;color:var(--ink)}.links a:hover b{color:var(--ice)}
.links span{display:block;margin-top:5px;font-size:15px;line-height:1.45;color:var(--soft)}
.crumbs{display:block;font-size:14px;color:var(--mute);margin-bottom:18px}
.crumbs a{color:var(--mute);font-size:14px;font-weight:500}
.prose .lead{font-size:clamp(18px,1.8vw,21px);line-height:1.5;color:var(--ink);margin:18px 0 0}
.prose ol{padding:0;padding-inline-start:22px;color:var(--soft)}.prose .src li,.src a{font-size:14px;overflow-wrap:anywhere}
.calc{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));margin:32px 0 0;border-radius:28px;overflow:hidden;background:var(--navy)}
.calc form{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:18px 16px;align-content:start;padding:clamp(20px,3vw,32px)}
.calc [hidden]{display:none}
.calc label>span,.calc legend{display:block;font-size:14px;font-weight:600;color:var(--soft);margin-bottom:7px;padding:0}
.calc small{color:var(--mute);font-weight:500}
.calc input[type=number],.calc select{width:100%;height:52px;border:1px solid #9ccbff66;border-radius:14px;background:var(--night);color:var(--ink);font:600 19px Outfit,sans-serif;padding:0 14px}
.calc .long,.picks{grid-column:1/-1}
.picks{display:flex;flex-wrap:wrap;gap:14px 28px}
.picks fieldset{border:0;margin:0;padding:0;display:flex;flex-wrap:wrap}
.picks legend{float:none}
.picks label{position:relative;cursor:pointer}
.picks input{position:absolute;inset:0;opacity:0;margin:0;width:100%;height:100%;cursor:pointer}
.picks label span{margin:0;min-width:74px;min-height:46px;display:grid;place-items:center;padding:0 14px;background:var(--night);color:var(--soft)}
.picks label:first-of-type span{border-radius:14px 0 0 14px}.picks label:last-of-type span{border-radius:0 14px 14px 0}
.picks input:checked+span{background:var(--blue);color:#fff}
.picks input:focus-visible+span,.calc input[type=number]:focus-visible,.calc select:focus-visible,.links a:focus-visible,.table:focus-visible{outline:3px solid var(--ice);outline-offset:2px}
#result{background:var(--blue);color:#fff;padding:clamp(22px,3vw,34px);display:flex;flex-direction:column;justify-content:center;min-height:300px}
#result p{color:#fff;font-size:16px;margin:12px 0 0}
#result .figure{font-size:clamp(64px,8vw,104px)}#result .figure small{font-size:.26em;color:#dbe9ff;margin-left:.3em;letter-spacing:0}
#result .verdict{font:600 24px/1.2 Outfit,sans-serif;margin-top:10px}
.scale{position:relative;display:flex;gap:3px;height:12px;margin:18px 0 8px}
.scale i{flex-basis:0;background:#ffffff59}.scale i:first-child{border-radius:6px 0 0 6px}.scale i:last-child{border-radius:0 6px 6px 0}
.scale:after{content:"";position:absolute;left:var(--at);top:-6px;width:6px;height:24px;margin-left:-3px;border-radius:3px;background:#fff}
.demo{margin:30px 0 0;display:flex;gap:14px}
.demo img,.demo video{display:block;width:min(260px,100%);height:auto;aspect-ratio:12/17;object-fit:cover;border-radius:28px;background:var(--navy)}
.demo.two img{width:min(260px,calc(50% - 7px))}
.next{margin:48px 0 0;padding:clamp(24px,3vw,36px);border-radius:28px;background:var(--navy)}
.prose .next h2{margin:0;font-size:clamp(26px,3vw,34px)}.next .cta{margin-top:20px}.prose .next .more{color:var(--ice)}
@media (max-width:760px){.calc{grid-template-columns:minmax(0,1fr)}#result{min-height:250px}}

@media (max-width:900px){
  nav a.hide{display:none}nav{gap:16px}
  .in2{grid-template-columns:minmax(0,1fr)}
  .journey{display:block}
  .stick{z-index:0}
  .stick .cut{inset:9% 0 auto;height:56%}
  .chapters{position:relative;z-index:1;margin-top:-100vh;margin-top:-100svh;padding:0;pointer-events:none}
  .chapter{min-height:118vh;justify-content:flex-end;padding:0 20px 7vh;background:linear-gradient(#050b1800 52%,#050b18eb 70%,#050b18 84%,#050b18 97%,#050b1800)}
  .chapter.first{min-height:100vh;min-height:100svh;padding-bottom:28px}
  .chapter>*{pointer-events:auto}
  .chapter h1{font-size:clamp(36px,10.4vw,56px)}
  .chapter p{margin-top:14px;font-size:17px}.cta{margin-top:20px;gap:8px 20px}
  .chapter .figure{font-size:104px;margin-top:8px}
  .holdroad{height:58vh}
  .coachband{min-height:100vh}.coachband video{width:100%}
  .coachband:before{background:linear-gradient(#050b18,#050b1800 16%,#050b1800 46%,#050b18f2 78%,#050b18)}
  .over{margin:0;padding-bottom:40px}
  .glass{height:440px}
}
nav a,.brand{white-space:nowrap}
@media (max-width:520px){.sound span{display:none}.bar{padding-left:16px;padding-right:16px;gap:10px}nav{gap:12px}nav a.pill{padding:11px 14px;font-size:14px}.brand{gap:7px;font-size:18px}.brand img{width:34px;height:34px}.crumbs{white-space:normal}}
@media (prefers-reduced-motion:reduce){*{animation:none!important;transition:none!important;scroll-behavior:auto!important}}
`;
