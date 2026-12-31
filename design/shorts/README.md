# Shorts

Finished vertical videos and what they were built from, so a lost machine cannot take them away.

| Video | What it is |
| --- | --- |
| `saturday-ar/squeeze-fit-saturday-comedy-ar.mp4` | "I will start on Saturday": Egyptian Arabic comedy, 62 s, 1080 × 1920. The coach talks to a man with an excuse for each day. |
| `stopwatch-ar/stopwatch-ar.mp4` | "This one is not for watching, it is a workout": Egyptian Arabic, 72 s, 1080 × 1920. The viewer holds a plank with the coach for 30 real seconds, then hears that earphones are enough to follow the time, and sees laps, intervals and the lock screen timer. |
| `muscles-ar/muscles-ar.mp4` | "If your muscles could talk": Egyptian Arabic comedy, 66 s, 1080 × 1920. Four lifts done wrong, the muscle that pays for it complains, then the right form. Made from the coach pictures in the app. |
| `muscles-ar/muscles-ar-tiktok.mp4` | The same video without the ad, 56 s, for TikTok. It ends on "Which of your muscles is complaining? Write it in the comments", and a small app name stays on the whole time. |
| `muscles-ar/muscles-ar-episode-1.mp4` | "The muscles talk, episode 1", 46 s, made to bring followers: it opens on the best reaction, shows the series name and episode number, asks for a follow once in the middle, and ends on a piece of episode 2 (`forgotten-ar`) with no ad. |
| `forgotten-ar/forgotten-ar.mp4` | "The forgotten muscles": Egyptian Arabic comedy, 52 s, 1080 × 1920. The calf, the rear shoulder and the grip complain under cobwebs while the chest shows off, then one exercise for each. The app and Google Play mark stays on for the whole video. |
| `thief-ar/thief-ar.mp4` | "Who stole the workout?": Egyptian Arabic comedy, 60 s, 1080 × 1920. The arm steals the row, the shoulder steals the bench press and the neck steals the lateral raise, then one cue closes each case. It ends on a question for the comments and the squeeze ending. A small app name stays on until the ending. |
| `reps-ar/reps-ar.mp4` | "The last two reps": Egyptian Arabic comedy, 38 s, 1080 × 1920. The arm sleeps through the easy reps and wakes up just as the coach stops. Then why the last hard reps count, and when to add weight. A small app name stays on until the ending. |
| `facts-ar/facts-ar.mp4` | "Five facts you will call impossible": Egyptian Arabic, 56 s, 1080 × 1920. Where fat goes, one arm training the other, taller in the morning, stronger on the way down, and muscles that remember. Made from the coach pictures in the app. |
| `diet-ar/diet-ar.mp4` | "You eat little and lose nothing? The secret is in your food": Egyptian Arabic, 54 s, 1080 × 1920. Oil, weighing chicken cooked, the apple and its juice, and packed food. The food is 3D, made in the page. |
| `bread-ar/bread-ar.mp4` | "Food secrets 2: brown bread is not always better": Egyptian Arabic, 33 s, 1080 × 1920. Made to win followers: no store badge, ends on "follow us" and names the next part, rice. |
| `inside-ar/inside-ar-episode-1.mp4` | "Inside a second 1: your muscle hears you": Egyptian Arabic, 58 s, 1080 × 1920. Two men lift the same weight, one of them thinks about his muscle. The brain, the nerve, the fibres and the visitor at the end are 3D scenes made in Blender. New characters in `characters/`. No store badge; ends on a question for episode 2. |
| `workers-ar/workers-ar-episode-1.mp4` | "The workers in your muscles 1": Egyptian Arabic, 65 s, 1080 × 1920. A cartoon drawn and animated in code: a foreman and his boy repair torn fibres. The idea is that muscle nuclei move to the damage ([Roman 2021](https://research.monash.edu/en/publications/muscle-repair-after-physiological-damage-relies-on-nuclear-migrat/)); the protein tip rests on [Res 2012](https://pubmed.ncbi.nlm.nih.gov/22330017/). Replaces `inside-ar`. No store badge; ends on a follow line and a question for episode 2. |
| `workers-ar/workers-ar-episode-2.mp4` | "The workers in your muscles 2: who eats the muscle?": Egyptian Arabic, 57 s, 1080 × 1920. The monster turns out to be a supply clerk who feeds the heart and brain at night. Sources: [overnight loss](https://pmc.ncbi.nlm.nih.gov/articles/PMC9218947), [sleep while dieting](https://pubmed.ncbi.nlm.nih.gov/20921542/) (10 people), [lifting while dieting](https://pmc.ncbi.nlm.nih.gov/articles/PMC9285060). Ends on a follow line and a question for episode 3. |
| `workers-ar/workers-ar-episode-3.mp4` | "The workers in your muscles 3: why the muscle swells": Egyptian Arabic, 62 s, 1080 × 1920. A blood drop plumber explains the pump: work leaves waste that pulls water in. Sources: [rest periods and swelling](https://www.jstage.jst.go.jp/article/jpfsm/8/4/8_165/_article/-char/en) (42 young men, light leg extensions), [what the pump is](https://us.humankinetics.com/blogs/excerpt/is-the-pump-a-signal-for-hypertrophy), [stored carbohydrate holds water](https://pmc.ncbi.nlm.nih.gov/articles/PMC6019055). Ends on a follow line and a question for episode 4. |

To build one again, in `src`: `gen.py` (voice), `audio.py` (timing), `matte.py`, `pup.py`, `pupj.py` and `bg.py` (the characters), `mix.py` (music and sound), then `page.html` drawn frame by frame by `shot.js` and joined with ffmpeg. The scripts point at a scratch folder: change the paths at the top first. `three` 0.170.0 goes in `src/three`.

For `stopwatch-ar`: `gen.py`, `audio.py`, then `mat.py`, `fixm.py` and `warp.py` cut the coach out and slow the plank clip to 30 seconds; `mk.py` builds `page.html` from `body.js`; `mix.py` makes the sound. The earphones scene and the new interval line came later: `t2.py` and `t3.py` record them, and `add.py` places them into the first voice track (`tl_v2.json` and its audio).

For `muscles-ar`: `audio.py` gives each muscle its own voice; `up.py`, `cut.py`, `brand.py` and `machine.py` prepare the coach pictures; `warp.py` makes the faults and `morph.py` the moves between poses; then `mk.py`, `shot.js` and `mix.py`. It reuses pieces of the two videos above. The version without the ad is made by `src/no_ad/`: `prepare.py` cuts the old voice and page, and the mark (`mark1.png` small, `mark0.png` with Google Play) is laid over the frames in ffmpeg. Episode 1 is made by `src/episode_1/`: `rb.js` renders the pieces of `forgotten-ar`, `build.py` joins the frames and the voice, then `page.html`, `shot.js` and `mix.py`; `page_v4.html` is the page its other frames come from.

For `facts-ar`: `g.py` (voice) and `audio.py` (timing); `prep.py`, `up.py`, `cut.py`, `bench.py`, `bar.py` and `assets.py` prepare the coach pictures; then `mk.py`, `shot.js` and `mix.py`.

Sources for the facts: [where fat goes, 84% as carbon dioxide](https://pubmed.ncbi.nlm.nih.gov/25516540/), [the untrained arm gains about 8%](https://pubmed.ncbi.nlm.nih.gov/15075311/), [height through the day](https://pubmed.ncbi.nlm.nih.gov/19937492/), [about 40% stronger lowering than lifting](https://pmc.ncbi.nlm.nih.gov/articles/PMC10185641), [muscles come back faster after a break](https://www.npr.org/sections/shots-health-news/2024/11/25/nx-s1-5197829/muscle-memory-weight-lifting-lost-strength).

For `diet-ar`: `rec.py` and `fix.py` (voice), `audio.py` (timing), then `mk.py`, `shot.js` and `mix.py`. The food, the bottle, the pan and the scale are `three` shapes built in `body.js`.

Sources: [people reported 47% less than they ate](https://pubmed.ncbi.nlm.nih.gov/1454084/), [chicken raw and cooked](https://biologyinsights.com/how-many-calories-in-a-chicken-breast-raw-vs-cooked/), [an apple against its juice](https://pubmed.ncbi.nlm.nih.gov/19110020/), [about 500 more calories a day on packed food](https://www.nih.gov/news-events/news-releases/nih-study-finds-heavily-processed-foods-cause-overeating-weight-gain). The oil figure is the common 120 calories a tablespoon.

For `bread-ar`: `rec.py` (voice), `audio.py` (timing), then `mk.py`, `shot.js` and `mix.py`. Captions sit higher than in the others, clear of the TikTok buttons.

Sources: [brown colour can come from caramel or molasses](https://www.health.harvard.edu/blog/whole-grain-or-no-grain-food-labels-can-be-misleading-2020093021025), [calories and fibre of white and whole wheat bread](https://www.foodstruct.com/food/white-bread), [freezing and toasting bread, 10 people](https://www.nature.com/articles/1602746).

For `forgotten-ar`: `rec.py` and `audio.py` (voices), `prep.py`, `up.py`, `cut.py` and `morph2.py` (coach pictures), then `mk.py`, `shot.js` and `mix.py`. It builds on `muscles-ar`.

For `thief-ar`: `script.py`, `tts.py` and `audio.py` (voices), `tail.py` (room for the question and the ending), `props.py` (whole bars and bench, the arm raise and the fast moves from the app's coach pictures), then `mk.py`, `shot.js` and `mix.py`. `page.html` is the finished page. It builds on `forgotten-ar`.

For `reps-ar`: `script.py`, `rec.py` and `audio.py` (voices), `tail.py`, then `mk.py`, `shot.js` and `mix.py`. The curl pictures come from `muscles-ar`. `page.html` is the finished page. It builds on `thief-ar`.

Sources: [calf growth in the stretched part of the raise, 42 untrained women](https://pubmed.ncbi.nlm.nih.gov/37015016/), [the bench press hardly works the rear shoulder](https://pmc.ncbi.nlm.nih.gov/articles/PMC7706677). The face pull and the 30 second hang are common coaching advice, not study results.
