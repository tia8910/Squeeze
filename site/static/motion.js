/*
 * The home page's motion: the coach as a hologram that follows the page, a bar to load, a shaker
 * to fill and a road to slide along. Plain canvas, no library.
 *
 * The page reads in full without it. Each drawing runs only while it is on screen, and for people
 * who ask for less motion it draws once per change instead of every frame. Nothing is collected
 * or sent; sounds play only after the visitor turns them on.
 */
(() => {
  const doc = document;
  const $ = (id) => doc.getElementById(id);
  const journey = $("journey");
  if (!journey) return;
  const TAU = Math.PI * 2;
  const clamp = (v, a = 0, b = 1) => Math.min(b, Math.max(a, v));
  const mix = (a, b, t) => a + (b - a) * t;
  const ease = (t) => 1 - (1 - clamp(t)) ** 3;
  const glide = (t) => {
    const c = clamp(t);
    return c * c * (3 - 2 * c);
  };
  const still = matchMedia("(prefers-reduced-motion: reduce)").matches;
  doc.documentElement.classList.add("live");

  /* ---- sound, off until asked for ---- */
  let loud = false;
  const sounds = {};
  const play = (name, level = 0.6) => {
    if (!loud) return;
    const a = sounds[name] ??= new Audio(`/static/sfx-${name}.mp3`);
    a.volume = level;
    a.currentTime = 0;
    a.play().catch(() => {});
  };
  const sound = $("sound");
  if (sound) {
    sound.hidden = false;
    sound.addEventListener("click", () => {
      loud = !loud;
      sound.setAttribute("aria-pressed", String(loud));
      play("reveal");
    });
  }

  /* ---- canvases: sized to their box, drawn only in view ---- */
  const scenes = [];
  const scene = (id, draw) => {
    const c = $(id);
    if (!c) return null;
    const s = { c, x: c.getContext("2d"), w: 0, h: 0, seen: false, dirty: true, draw };
    scenes.push(s);
    new IntersectionObserver((e) => {
      s.seen = e[e.length - 1].isIntersecting;
      s.dirty = true;
    }, { rootMargin: "80px" }).observe(c);
    new ResizeObserver(() => {
      const r = Math.min(devicePixelRatio || 1, innerWidth < 900 ? 1.75 : 2);
      s.w = c.clientWidth;
      s.h = c.clientHeight;
      c.width = Math.round(s.w * r);
      c.height = Math.round(s.h * r);
      s.r = r;
      s.dirty = true;
    }).observe(c);
    return s;
  };
  const touch = () => scenes.forEach((s) => s.dirty = true);
  const loop = (t) => {
    for (const s of scenes) {
      if (!s.seen || !s.w || (still && !s.dirty)) continue;
      s.dirty = false;
      s.x.setTransform(s.r, 0, 0, s.r, 0, 0);
      s.x.clearRect(0, 0, s.w, s.h);
      s.draw(s.x, s.w, s.h, t);
    }
    requestAnimationFrame(loop);
  };

  /* ---- the body in light ---- */
  let body = null;
  const ink = ["#0f2f73", "#1450c8", "#1768ff", "#2a86ff", "#36a0ff", "#64b6ff", "#9ccbff", "#cfe6ff", "#ffffff"];
  const lists = ink.map(() => []);
  /** o: a turn, fat, lit group and how much, cut below, fly apart 0 to 1, dim, t for the light band. */
  const light = (x, cx, top, tall, o) => {
    if (!body) return;
    const p = body.p;
    const s = tall / 1000;
    const ca = Math.cos(o.a || 0);
    const sa = Math.sin(o.a || 0);
    const fat = o.fat || 0;
    const fly = o.fly || 0;
    for (const l of lists) l.length = 0;
    const band = still || o.t === undefined ? -999 : (o.t * 0.17) % 1500;
    for (let i = 0; i < p.length; i += 5) {
      let X = p[i];
      let Y = p[i + 1];
      if (o.cut !== undefined && Y > o.cut) continue;
      let Z = p[i + 2] * 1.05;
      const g = p[i + 3];
      const waist = Math.exp(-(((Y - 470) / 105) ** 2));
      const hip = Math.exp(-(((Y - 600) / 120) ** 2));
      const k = fat * (0.034 * waist + 0.018 * hip + 0.006);
      if (g === 2) X += Math.sign(X) * k * 105;
      else X *= 1 + k;
      Z *= 1 + k * 1.6;
      const far = (i / 5) % 5 === 0;
      if (far) Z *= -0.7;
      let px = X * ca + Z * sa;
      let b = p[i + 4] * 0.72 + 1 + (Z * ca - X * sa) / 60 - (far ? 3 : 0);
      if (o.lit !== undefined && o.glow) b = mix(b, g === o.lit ? b * 0.5 + 5 : b * 0.45, o.glow);
      if (o.dim) b *= o.dim;
      b += Math.max(0, 1 - Math.abs(Y - band) / 45) * 3;
      if (Y > 880) b *= (1000 - Y) / 120;
      if (fly) {
        const n = i / 5;
        px += Math.sin(n * 1.7) * fly * (260 + n % 7 * 60);
        Y += Math.cos(n * 2.3) * fly * 240 - fly * fly * 120;
        b *= 1 - fly * 0.75;
      }
      if (b < 0.5) continue;
      lists[Math.min(8, b | 0)].push(cx + px * s, top + Y * s);
    }
    const d = tall > 560 ? 2 : 1.6;
    for (let n = 0; n < 9; n++) {
      x.fillStyle = ink[n];
      const l = lists[n];
      for (let i = 0; i < l.length; i += 2) x.fillRect(l[i], l[i + 1], d, d);
    }
  };
  const stand = (x, cx, y, tall, t, alpha = 1) => {
    x.globalAlpha = alpha;
    for (let k = 0; k < 3; k++) {
      x.strokeStyle = `rgba(54,160,255,${0.55 - k * 0.17})`;
      x.lineWidth = 1.4;
      x.beginPath();
      x.ellipse(cx, y, tall * (0.18 + k * 0.07), tall * (0.027 + k * 0.011), 0, 0, TAU);
      x.stroke();
    }
    if (!still) {
      x.strokeStyle = "#fff";
      x.lineWidth = 2;
      x.beginPath();
      x.ellipse(cx, y, tall * 0.32, tall * 0.049, 0, t / 900, t / 900 + 0.5);
      x.stroke();
    }
    x.globalAlpha = 1;
  };

  /* ---- the journey: he stays while the page goes by ---- */
  const coach = new Image();
  coach.src = "/static/coach-cut.webp";
  coach.onload = touch;
  let at = 0; // which chapter, 0 to 4, with the fraction on the way to the next
  let shown = 0;
  let spin = 0;
  let held = null;
  let from = 0;
  const chapters = [...journey.querySelectorAll(".chapter")];
  const place = () => {
    const mid = innerHeight * (innerWidth > 900 ? 0.5 : 0.72);
    let v = 0;
    chapters.forEach((c, i) => {
      const r = c.getBoundingClientRect();
      if (r.top <= mid) v = i + clamp((mid - r.top) / r.height, 0, 1);
    });
    at = clamp(v - 0.5, 0, chapters.length - 1);
    if (still) touch();
  };
  addEventListener("scroll", place, { passive: true });
  addEventListener("resize", place);
  /** How present chapter n is: 1 in the middle of it, 0 a little past its ends. */
  const near = (n) => glide(1.6 - Math.abs(shown - n) * 2.2);
  const groups = [[0, "Shoulders", 78, -140, 285], [1, "Chest", 71, 60, 330], [2, "Arms", 66, -185, 470], [3, "Abs", 58, 50, 470], [5, "Legs", 44, -90, 780]];
  const rings = [["Neck", 176, 62, "38 cm"], ["Waist", 520, 122, "84 cm"], ["Hips", 610, 132, "97 cm"]];
  const bones = [[1, 2], [1, 3], [3, 5], [2, 4], [4, 6], [1, 7], [2, 8], [7, 8], [7, 9], [8, 10]];
  let lastLit = -1;
  const label = (x, text, value, X, Y, right, alpha) => {
    x.globalAlpha = alpha;
    x.font = "600 14px Inter,sans-serif";
    const w1 = x.measureText(text).width;
    x.font = "600 17px Outfit,sans-serif";
    const w = w1 + x.measureText(value).width + 30;
    const L = clamp(right ? X : X - w, 6, x.canvas.clientWidth - w - 6);
    x.fillStyle = "#0b2352";
    x.beginPath();
    x.roundRect(L, Y - 16, w, 32, 11);
    x.fill();
    x.font = "600 14px Inter,sans-serif";
    x.textAlign = "left";
    x.fillStyle = "#fff";
    x.fillText(text, L + 11, Y + 5);
    x.fillStyle = "#9ccbff";
    x.font = "600 17px Outfit,sans-serif";
    x.fillText(value, L + 19 + w1, Y + 6);
    x.globalAlpha = 1;
    return right ? L : L + w;
  };
  scene("holo", (x, w, h, t) => {
    if (!from) from = t;
    shown = still ? Math.round(at) : shown + (at - shown) * 0.09;
    const wide = innerWidth > 900;
    const tall = wide ? Math.min((h - 76) * 0.92, w * 1.25) : Math.min(h * 0.56, w * 1.2);
    const cx = w / 2;
    const top = wide ? 76 + (h - 76 - tall) * 0.35 : h * 0.09;
    const pose = near(1);
    const tape = near(2);
    const parts = near(3);
    const last = near(4);
    // Arriving, the laser takes him from photo to light.
    const laser = still ? 1 : glide((t - from - 700) / 2400);
    const turnBy = tape * (shown - 2) * Math.PI * 1.1 + parts * Math.sin(t / 1400) * 0.3 + last * Math.sin(t / 1700) * 0.55;
    const idle = still ? 0 : near(0) * laser * Math.sin(t / 1500) * 0.32;
    const a = spin + idle + (still ? 0 : turnBy);
    if (held === null && !still) spin *= 0.985;

    const glow = x.createRadialGradient(cx, top + tall * 0.42, 10, cx, top + tall * 0.42, Math.min(tall * 0.62, w / 2));
    glow.addColorStop(0, "rgba(23,104,255,.30)");
    glow.addColorStop(1, "rgba(23,104,255,0)");
    x.fillStyle = glow;
    x.fillRect(0, 0, w, h);
    stand(x, cx, top + tall * 0.985, tall, t);

    const cut = laser * 1040 - 20;
    if (laser < 1 && coach.complete && coach.naturalWidth && body) {
      const ph = tall / body.h;
      const pw = ph * body.ar;
      x.save();
      x.beginPath();
      x.rect(0, top + cut * tall / 1000, w, h);
      x.clip();
      x.drawImage(coach, cx - pw * body.cx, top - ph * body.top, pw, ph);
      x.restore();
    }
    const beat = parts > 0.5 ? Math.floor(((shown - 2.62) / 0.76) * 5) : -1;
    const g = groups[clamp(beat, 0, 4)];
    if (beat !== lastLit && beat >= 0 && beat < 5) play("lock", 0.35);
    lastLit = beat;
    light(x, cx, top, tall, {
      a, t, cut: laser < 1 ? cut : undefined, dim: 1 - pose * 0.5, lit: g[0], glow: beat >= 0 && beat < 5 ? parts : 0,
    });
    if (laser < 1) {
      const y = top + cut * tall / 1000;
      const l = x.createLinearGradient(0, y - 90, 0, y);
      l.addColorStop(0, "rgba(54,160,255,0)");
      l.addColorStop(1, "rgba(54,160,255,.4)");
      x.fillStyle = l;
      x.fillRect(cx - tall * 0.36, y - 90, tall * 0.72, 90);
      x.fillStyle = "#fff";
      x.fillRect(cx - tall * 0.4, y - 1, tall * 0.8, 2.5);
      for (let i = 0; i < 18; i++) {
        const up = (i * 37 + t * 0.09) % 60;
        x.globalAlpha = 1 - up / 60;
        x.fillRect(cx - tall * 0.36 + (i * 97.3 + t * 0.3) % (tall * 0.72), y - up, 2, 2);
      }
      x.globalAlpha = 1;
    }
    const s = tall / 1000;
    if (pose > 0.02 && body) {
      const J = body.j.map(([X, Y]) => [cx + X * Math.cos(a) * s, top + Y * s]);
      x.strokeStyle = "#fff";
      x.lineWidth = 2.5;
      x.lineCap = "round";
      bones.forEach(([p, q], i) => {
        const k = clamp(pose * 2 - i * 0.1);
        if (!k) return;
        x.globalAlpha = 0.9 * k;
        x.beginPath();
        x.moveTo(...J[p]);
        x.lineTo(mix(J[p][0], J[q][0], k), mix(J[p][1], J[q][1], k));
        x.stroke();
      });
      J.forEach(([X, Y], i) => {
        const r = still ? 0 : (t / 1400 + i * 0.13) % 1;
        x.globalAlpha = pose * (1 - r);
        x.strokeStyle = "#36a0ff";
        x.beginPath();
        x.arc(X, Y, 5 + r * 14, 0, TAU);
        x.stroke();
        x.globalAlpha = pose;
        x.fillStyle = "#fff";
        x.beginPath();
        x.arc(X, Y, 4.5, 0, TAU);
        x.fill();
      });
      x.globalAlpha = 1;
    }
    if (tape > 0.02) {
      rings.forEach(([name, Y, half, cm], i) => {
        const k = clamp(tape * 1.5 - i * 0.2);
        const y = top + Y * s;
        x.lineWidth = 3;
        x.globalAlpha = k;
        x.strokeStyle = "#fff";
        x.beginPath();
        x.ellipse(cx, y, half * s * 1.12, half * s * 0.26, 0, 0.1, 0.1 + TAU * k);
        x.stroke();
        const right = i % 2 === 0;
        const X = right ? cx + 235 * s : cx - 235 * s;
        const e = label(x, name, cm, X, y, right, k);
        x.globalAlpha = k * 0.7;
        x.lineWidth = 1;
        x.strokeStyle = "#9ccbff";
        x.beginPath();
        x.moveTo(cx + (right ? 1 : -1) * half * s * 1.12, y);
        x.lineTo(e, y);
        x.stroke();
        x.globalAlpha = 1;
      });
    }
    if (parts > 0.02) {
      groups.forEach(([, name, score, X, Y], i) => {
        const k = still ? 1 : clamp((shown - 2.62 - i * 0.152) * 14) * parts;
        if (k <= 0) return;
        const px = cx + X * Math.cos(a) * s;
        const py = top + Y * s;
        const right = X > 0;
        const lx = right ? cx + 250 * s : cx - 250 * s;
        const e = label(x, name, String(Math.round(score * k)), lx, py - 20 * s, right, k);
        x.globalAlpha = k * 0.7;
        x.strokeStyle = "#9ccbff";
        x.lineWidth = 1;
        x.beginPath();
        x.moveTo(px, py);
        x.lineTo(e, py - 20 * s);
        x.stroke();
        x.globalAlpha = k;
        x.fillStyle = "#fff";
        x.beginPath();
        x.arc(px, py, 3.5, 0, TAU);
        x.fill();
        x.globalAlpha = 1;
      });
    }
  });
  const turn = (el) => {
    el.addEventListener("pointerdown", (e) => {
      if (e.pointerType === "mouse" && e.button) return;
      held = e.clientX;
      el.setPointerCapture?.(e.pointerId);
    });
    el.addEventListener("pointermove", (e) => {
      if (held === null) return;
      spin += (e.clientX - held) * 0.011;
      held = e.clientX;
      touch();
    });
    for (const n of ["pointerup", "pointercancel"]) el.addEventListener(n, () => held = null);
  };
  turn($("holo"));

  /* ---- the road ---- */
  const dial = $("dial");
  let road = dial ? +dial.value : 0;
  let roadNow = road;
  const legs = [[0, 19.2, "8 September"], [390, 16.4, "Today"], [1000, 12, "14 June"]];
  const fatAt = (v) => v <= 390 ? mix(19.2, 16.4, v / 390) : mix(16.4, 12, (v - 390) / 610);
  const dateAt = (v) => {
    const hit = legs.find((l) => Math.abs(l[0] - v) < 8);
    if (hit) return hit[2];
    const d = new Date(Date.UTC(2026, 8, 8) + Math.round(v * 0.279) * 864e5);
    return d.toLocaleDateString("en-GB", { day: "numeric", month: "long", timeZone: "UTC" });
  };
  let roadSpin = 0.5;
  scene("roadholo", (x, w, h, t) => {
    roadNow = still ? road : roadNow + (road - roadNow) * 0.12;
    if (!still && held === null) roadSpin += 0.006;
    const tall = Math.min(h * 0.9, w * 1.3);
    stand(x, w / 2, h * 0.02 + tall * 0.985, tall, t);
    light(x, w / 2, h * 0.02, tall, { a: roadSpin + spin, t, fat: fatAt(roadNow) - 12 });
    $("roadfat").textContent = fatAt(roadNow).toFixed(1);
  });
  const slide = () => {
    road = +dial.value;
    dial.style.setProperty("--v", `${road / 10}%`);
    $("roaddate").textContent = dateAt(road);
    touch();
  };
  if (dial) {
    dial.addEventListener("input", slide);
    slide();
    turn($("roadholo"));
  }

  /* ---- the bar ---- */
  const discs = [[25, 0.96, 24, 1], [20, 0.96, 21, 0], [15, 0.82, 19, 1], [10, 0.68, 17, 2], [5, 0.5, 14, 2], [2.5, 0.38, 11, 2], [1.25, 0.3, 8, 2]];
  const faces = [["#6db7ff", "#1768ff", "#0a3aa8"], ["#5a78b8", "#1b3b80", "#0b1e47"], ["#dfe5ee", "#9aa4b4", "#4d576a"]];
  let kg = 80;
  let best = 80;
  let shake = 0;
  let plates = [];
  const loadBar = () => {
    let rest = (kg - 20) / 2;
    const need = [];
    for (const d of discs) {
      while (rest >= d[0] - 1e-6) {
        need.push(d);
        rest -= d[0];
      }
    }
    const on = plates.filter((p) => !p.off);
    let same = 0;
    while (same < on.length && same < need.length && on[same].d === need[same]) same++;
    on.slice(same).forEach((p) => p.off = true);
    need.slice(same).forEach((d, i) => plates.push({ d, x: still ? 0 : 1 + i * 0.16, v: 0 }));
    if (still) plates = plates.filter((p) => !p.off);
    if (need.length > same) play("plate", 0.45);
    $("kg").textContent = String(kg);
    touch();
  };
  let sparks = [];
  let goldAt = -1e9;
  scene("bar", (x, w, h, t) => {
    const cy = h / 2 + (still ? 0 : shake * Math.sin(t / 38) * 9);
    shake *= 0.93;
    const sleeve = w * 0.3;
    const steel = x.createLinearGradient(0, cy - 9, 0, cy + 9);
    steel.addColorStop(0, "#eef2f8");
    steel.addColorStop(0.5, "#9aa4b4");
    steel.addColorStop(1, "#5e687a");
    x.fillStyle = steel;
    x.fillRect(0, cy - 4.5, w, 9);
    x.fillRect(0, cy - 9, sleeve, 18);
    x.fillRect(w - sleeve, cy - 9, sleeve, 18);
    x.fillStyle = "#7d8798";
    x.fillRect(sleeve - 9, cy - 17, 8, 34);
    x.fillRect(w - sleeve + 1, cy - 17, 8, 34);
    let from1 = sleeve - 10;
    const k = clamp(w / 900, 0.62, 1.5);
    for (const p of plates) {
      const W = p.d[2] * k;
      const H = h * p.d[1];
      const X = from1 - W - p.x * w * 0.3;
      const face = x.createLinearGradient(0, cy - H / 2, 0, cy + H / 2);
      faces[p.d[3]].forEach((c, i) => face.addColorStop([0, 0.28, 1][i], c));
      x.globalAlpha = clamp(1.25 - p.x);
      for (const L of [X, w - X - W]) {
        x.fillStyle = face;
        x.beginPath();
        x.roundRect(L, cy - H / 2, W - 2, H, 5);
        x.fill();
        x.fillStyle = "rgba(255,255,255,.28)";
        x.fillRect(L + 3, cy - H / 2 + 6, 1.5, H - 12);
      }
      x.globalAlpha = 1;
      from1 -= W;
    }
    for (const p of plates) {
      if (p.off) p.v += 0.0026;
      else p.v = (p.v - p.x * 0.05) * 0.77;
      p.x += p.v;
    }
    plates = plates.filter((p) => !(p.off && p.x > 1.4));
  });
  const set = (n) => {
    kg = clamp(kg + n, 20, 200);
    loadBar();
  };
  if ($("bar")) {
    $("more").addEventListener("click", () => set(2.5));
    $("less").addEventListener("click", () => set(-2.5));
    $("lift").addEventListener("click", () => {
      shake = 1;
      const record = kg > best;
      $("said").textContent = record
        ? `New record. ${kg} kg beats ${best}.`
        : `Logged. ${kg} kg. Go past ${best} for a record.`;
      $("train").classList.toggle("gold", record);
      play(record ? "record" : "plate", 0.7);
      if (record) {
        best = kg;
        goldAt = performance.now();
        sparks = Array.from({ length: still ? 0 : 130 }, (_, i) => {
          const a = Math.random() * TAU;
          const v = 4 + Math.random() * 13;
          return { x: 0, y: 0, vx: Math.cos(a) * v, vy: Math.sin(a) * v - 4, s: 2 + Math.random() * 4, r: a, c: ["#f5c55e", "#fde68a", "#fff", "#f59e0b"][i % 4] };
        });
        setTimeout(() => $("train").classList.remove("gold"), 3600);
      }
      touch();
    });
    loadBar();
    plates.forEach((p) => p.x = 0);
  }
  scene("burst", (x, w, h, t) => {
    const age = (t - goldAt) / 1000;
    if (still || age > 3.2) return;
    const cx = w / 2;
    const cy = h * 0.42;
    for (let k = 0; k < 3; k++) {
      const r = clamp((age - k * 0.13) / 1.2);
      if (r <= 0 || r >= 1) continue;
      x.strokeStyle = `rgba(245,197,94,${1 - r})`;
      x.lineWidth = 20 * (1 - r);
      x.beginPath();
      x.arc(cx, cy, ease(r) * Math.hypot(w, h) * 0.55, 0, TAU);
      x.stroke();
    }
    for (const s of sparks) {
      s.x += s.vx;
      s.y += s.vy;
      s.vy += 0.17;
      s.vx *= 0.985;
      s.r += 0.13;
      x.save();
      x.globalAlpha = clamp(3 - age);
      x.translate(cx + s.x, cy + s.y);
      x.rotate(s.r);
      x.fillStyle = s.c;
      x.fillRect(-s.s, -s.s * 0.4, s.s * 2.4, s.s * 0.8);
      x.restore();
    }
  });

  /* ---- the shaker ---- */
  const tones = ["#0a3aa8", "#64b6ff", "#ffffff"];
  const goal = 2235;
  const meals = [...doc.querySelectorAll("[data-meal]")];
  let level = [0, 0, 0];
  let slosh = 0;
  let pour = -1e9;
  const eaten = () => {
    const sum = [0, 0, 0];
    for (const m of meals) {
      if (m.getAttribute("aria-pressed") === "true") m.dataset.meal.split(",").forEach((g, i) => sum[i] += +g);
    }
    return sum;
  };
  const kcal = (g) => g[0] * 4 + g[1] * 4 + g[2] * 9;
  scene("shaker", (x, w, h, t) => {
    const want = eaten();
    if (t - pour > 420 || still) level = level.map((v, i) => still ? want[i] : v + (want[i] - v) * 0.055);
    slosh *= 0.985;
    const top = 40;
    const bot = h - 8;
    const H = bot - top;
    const W = Math.min(w * 0.44, H * 0.34);
    const B = W * 0.78;
    const cx = w / 2;
    const glass = () => {
      x.beginPath();
      x.moveTo(cx - W, top);
      x.lineTo(cx - B, bot - 28);
      x.quadraticCurveTo(cx - B, bot, cx - B + 28, bot);
      x.lineTo(cx + B - 28, bot);
      x.quadraticCurveTo(cx + B, bot, cx + B, bot - 28);
      x.lineTo(cx + W, top);
      x.closePath();
    };
    glass();
    x.fillStyle = "#081c45";
    x.fill();
    x.save();
    glass();
    x.clip();
    const tops = [];
    let y = bot;
    level.forEach((g, i) => {
      y -= g * (i === 2 ? 9 : 4) / goal * H * 0.92;
      tops.push(y);
    });
    const amp = still ? 0 : 3 + slosh * 18;
    for (let i = 2; i >= 0; i--) {
      if (bot - tops[i] < 1) continue;
      x.fillStyle = tones[i];
      x.beginPath();
      x.moveTo(cx - W - 6, bot + 6);
      for (let X = cx - W - 6; X <= cx + W + 6; X += 5) {
        x.lineTo(X, tops[i] + Math.sin(X / 30 + t / 420 + i * 1.4) * amp * (i === 2 ? 1 : 0.55) + (X - cx) * slosh * 0.13 * Math.sin(t / 190));
      }
      x.lineTo(cx + W + 6, bot + 6);
      x.fill();
    }
    x.fillStyle = "rgba(255,255,255,.5)";
    for (let i = 0; i < 22 && !still; i++) {
      const Y = bot - (t * 0.03 * (1 + i % 3 * 0.4) + i * 61) % H;
      if (Y < tops[2] + 10) continue;
      x.beginPath();
      x.arc(cx + Math.sin(i * 5.1 + t / 900) * B * 0.8, Y, 1.6 + i % 3, 0, TAU);
      x.fill();
    }
    x.restore();
    const p = (t - pour) / 1000;
    if (p < 1.4 && !still) {
      const foot = ease(p / 0.35) * tops[2];
      const head = clamp((p - 0.95) / 0.45) ** 2 * tops[2];
      x.fillStyle = "#fff";
      x.fillRect(cx - 8, head, 16, Math.max(0, foot - head));
    }
    glass();
    x.strokeStyle = "rgba(255,255,255,.75)";
    x.lineWidth = 3;
    x.stroke();
    const rim = x.createLinearGradient(cx - W, 0, cx + W, 0);
    rim.addColorStop(0, "#e3e8ef");
    rim.addColorStop(0.45, "#8c96a7");
    rim.addColorStop(1, "#f2f5f9");
    x.strokeStyle = rim;
    x.lineCap = "round";
    x.lineWidth = 12;
    x.beginPath();
    x.moveTo(cx - W - 4, top - 2);
    x.lineTo(cx + W + 4, top - 2);
    x.stroke();
    const n = Math.round(kcal(level)).toLocaleString("en-US");
    const ty = bot - H * 0.44;
    const size = Math.round(W * 0.56);
    x.textAlign = "center";
    const words = (c) => {
      x.fillStyle = c;
      x.font = `600 ${size}px Outfit,sans-serif`;
      x.fillText(n, cx, ty);
      x.font = "600 16px Inter,sans-serif";
      x.fillText(`of ${goal.toLocaleString("en-US")} kcal`, cx, ty + 28);
    };
    words("#fff");
    x.save();
    x.beginPath();
    x.rect(cx - W, tops[2], W * 2, Math.max(0, tops[0] - tops[2]));
    x.clip();
    words("#081c45");
    x.restore();
  });
  const totals = () => {
    const g = eaten();
    ["protein", "carbs", "fat"].forEach((n, i) => $(n) && ($(n).textContent = `${g[i]} g`));
    touch();
  };
  for (const m of meals) {
    m.addEventListener("click", () => {
      const on = m.getAttribute("aria-pressed") !== "true";
      m.setAttribute("aria-pressed", String(on));
      slosh = 1;
      if (on) {
        pour = performance.now();
        play("pour");
      }
      totals();
    });
  }
  totals();

  /* ---- nothing: a zero made of the same light ---- */
  let zero = null;
  const makeZero = () => {
    const c = doc.createElement("canvas");
    c.width = 260;
    c.height = 300;
    const z = c.getContext("2d");
    z.font = "700 330px Outfit,sans-serif";
    z.textAlign = "center";
    z.fillText("0", 130, 268);
    const d = z.getImageData(0, 0, 260, 300).data;
    zero = [];
    for (let i = 0; i < 9000 && zero.length < 2600; i++) {
      const X = (Math.sin(i * 12.9898) * 43758.5453 % 1 + 1) % 1 * 260 | 0;
      const Y = (Math.sin(i * 78.233) * 12543.123 % 1 + 1) % 1 * 300 | 0;
      if (d[(Y * 260 + X) * 4 + 3] > 120) zero.push([X - 130, Y - 150]);
    }
  };
  let gather = 0;
  scene("zero", (x, w, h, t) => {
    if (!zero) return;
    const r = $("zero").getBoundingClientRect();
    const go = still ? 1 : glide((innerHeight - r.top) / (innerHeight * 0.75));
    gather += (go - gather) * (still ? 1 : 0.07);
    const s = Math.min(w / 300, h / 320);
    const off = 1 - gather;
    zero.forEach(([X, Y], i) => {
      const a = i * 2.399;
      const breathe = still ? 0 : Math.sin(t / 900 + i) * 1.6;
      x.fillStyle = ink[3 + i % 6];
      x.globalAlpha = 0.35 + 0.65 * gather;
      x.fillRect(
        w / 2 + X * s + Math.cos(a) * off * (120 + i % 9 * 50) + breathe,
        h / 2 + Y * s + Math.sin(a) * off * (120 + i % 11 * 40) + Math.cos(t / 1100 + i) * (still ? 0 : 1.6),
        2.2,
        2.2,
      );
    });
    x.globalAlpha = 1;
  });

  /* ---- things that arrive once ---- */
  const arrive = new IntersectionObserver((es) => {
    for (const e of es) {
      if (!e.isIntersecting) continue;
      e.target.classList.add("in");
      arrive.unobserve(e.target);
    }
  }, { threshold: 0.25 });
  doc.querySelectorAll(".arrive").forEach((e) => arrive.observe(e));
  // Clips play only where they can be seen.
  const clips = new IntersectionObserver((es) => {
    for (const { target: v, isIntersecting } of es) {
      if (isIntersecting && !still) v.play().catch(() => {});
      else v.pause();
    }
  }, { rootMargin: "60px" });
  doc.querySelectorAll("video").forEach((v) => clips.observe(v));

  fetch("/static/coach-light.json").then((r) => r.json()).then((d) => {
    body = d;
    journey.classList.add("ready");
    touch();
    if (loud) play("laser");
  }).catch(() => {});
  (doc.fonts ? doc.fonts.load("700 100px Outfit") : Promise.resolve()).then(makeZero, makeZero).then(touch);
  place();
  shown = at;
  requestAnimationFrame(loop);
})();
