/*
 * The free calculators. Everything is worked out on this page; nothing typed here is sent or kept.
 */
import {
  bodyFatBand, bodyFatBounds, ffmi, ffmiBand, macros, navyBodyFat, oneRepMax, realChange,
} from "./formulas.js";

const form = document.querySelector("form[data-tool]");
const out = document.getElementById("result");

if (form && out) {
  let us = false;
  const field = (name) => form.elements.namedItem(name);
  const num = (name) => {
    const el = field(name);
    if (!el || el.value.trim() === "") return NaN;
    return Number(el.value);
  };
  const picked = (name) => form.querySelector(`input[name=${name}]:checked`)?.value;
  const cm = (name) => num(name) * (us ? 2.54 : 1);
  const kg = (name) => num(name) * (us ? 0.45359237 : 1);
  const height = () => us ? ((num("feet") || 0) * 12 + (num("inches") || 0)) * 2.54 : num("height");
  const one = (v) => v.toFixed(1);
  const mass = (v) => us ? `${one(v / 0.45359237)} lb` : `${one(v)} kg`;

  /* Built with text nodes, so nothing typed can become markup. */
  const show = (big, unit, title, lines, scale) => {
    out.replaceChildren();
    const add = (tag, cls, text) => {
      const el = document.createElement(tag);
      if (cls) el.className = cls;
      el.textContent = text;
      out.append(el);
      return el;
    };
    if (big) {
      const f = add("div", "figure", big);
      const s = document.createElement("small");
      s.textContent = unit;
      f.append(s);
    }
    if (title) add("p", "verdict", title);
    if (scale) {
      const bar = add("div", "scale", "");
      bar.setAttribute("aria-hidden", "true");
      bar.style.setProperty("--at", `${Math.min(100, Math.max(0, scale.at))}%`);
      for (const width of scale.widths) {
        const part = document.createElement("i");
        part.style.flexGrow = width;
        bar.append(part);
      }
    }
    for (const line of lines) add("p", "", line);
  };
  const wait = (text) => show("", "", "", [text]);

  const tools = {
    fat() {
      const female = picked("sex") === "female";
      const age = num("age");
      const bf = navyBodyFat({
        female, heightCm: height(), neckCm: cm("neck"), waistCm: cm("waist"), hipCm: female ? cm("hip") : 0,
      });
      if (bf === null) return wait("Fill in your tape measurements to see your body fat. Your waist should be bigger than your neck.");
      const range = `One tape reading is usually within about 4 points of a DEXA scan, so read it as ${
        Math.max(2, Math.round(bf - 4.2))
      } to ${Math.round(bf + 4.2)}%.`;
      if (!(age >= 18)) return show(one(bf), "%", "", [range, "These equations and categories were made for adults."]);
      const b = bodyFatBounds(female, age);
      const top = b[3] + 14;
      show(one(bf), "%", bodyFatBand(bf, female, age), [range], {
        at: bf / top * 100, widths: [b[0], b[1] - b[0], b[2] - b[1], b[3] - b[2], top - b[3]],
      });
    },
    ffmi() {
      const female = picked("sex") === "female";
      const r = ffmi({ heightCm: height(), weightKg: kg("weight"), bodyFat: num("bodyfat") });
      if (!r) return wait("Fill in your height, weight and body fat to see your FFMI.");
      show(one(r.value), "FFMI", ffmiBand(r.value, female), [
        `Lean mass ${mass(r.lean)}. Adjusted to a height of 1.80 m: ${one(r.adjusted)}.`,
        "If your body fat is off by 4 points, your FFMI moves by about " +
        `${one(0.04 * kg("weight") / (height() / 100) ** 2)}.`,
      ]);
    },
    orm() {
      const reps = num("reps");
      const best = oneRepMax(num("weight"), reps);
      if (best === null) return wait("Fill in the weight and the reps of your best recent set.");
      const unit = us ? "lb" : "kg";
      const step = us ? 5 : 2.5;
      const at = (p) => `${Math.round(best * p / step) * step} ${unit}`;
      show(one(best), unit, "Estimated one rep max", [
        `For 5 reps try about ${at(1 / (1 + 5 / 30))}, for 8 reps ${at(1 / (1 + 8 / 30))}, for 12 reps ${at(1 / 1.4)}.`,
        reps > 12 ? "Past 12 reps the formula overshoots, so this counts 12. A heavier set gives a better estimate." : "Rounded to plates you can load.",
      ]);
    },
    change() {
      const scatter = Number(field("method").value);
      const a = num("before");
      const b = num("after");
      const need = realChange(scatter);
      if (!(a > 0 && a < 71 && b > 0 && b < 71)) {
        return wait(`With this method two readings must differ by more than ${one(need)} points. Fill in yours.`);
      }
      const gap = b - a;
      const real = Math.abs(gap) > need;
      show(`${gap > 0 ? "+" : ""}${one(gap).replace("-", "\u2212")}`, "points", real ? (gap < 0 ? "A real drop" : "A real rise") : "No confirmed change yet", [
        real
          ? `That is more than the ${one(need)} points two readings of the same body can differ by with this method.`
          : `Two readings of the same body can differ by up to ${one(need)} points with this method, so this gap could be scatter. Keep going and measure again in two to four weeks.`,
      ]);
    },
    macros() {
      const bf = num("bodyfat");
      const r = macros({
        female: picked("sex") === "female", age: num("age"), heightCm: height(), weightKg: kg("weight"),
        bodyFat: Number.isNaN(bf) ? null : bf, days: Number(field("days").value), goal: field("goal").value,
      });
      if (!r) return wait("Fill in your age (13 or over), height and weight to see your calories and macros.");
      const lines = [
        `Protein ${r.protein} g, carbs ${r.carbs} g, fat ${r.fat} g.`,
        `Resting burn ${r.rest} kcal, daily burn about ${r.burn} kcal.`,
      ];
      if (r.teen) lines.push("Under 18 the plan is for training and growing, so it holds or adds calories and does not cut.");
      else if (r.held) lines.push("You are already at the lean or light end of healthy, so this holds your weight instead of cutting. A doctor can help you set a goal.");
      else if (r.floored) lines.push("Held at the least your body needs for your training, so expect a slower pace.");
      else if (r.rate) lines.push(`Pace: about ${mass(Math.abs(r.rate))} a week ${r.rate < 0 ? "down" : "up"}.`);
      show(String(r.calories), "kcal", "Your day", lines);
    },
  };

  const run = () => tools[form.dataset.tool]();

  const sync = () => {
    const hip = form.querySelector("[data-female]");
    if (hip) hip.hidden = picked("sex") !== "female";
    for (const el of form.querySelectorAll("[data-metric]")) el.hidden = us;
    for (const el of form.querySelectorAll("[data-us]")) el.hidden = !us;
    for (const el of form.querySelectorAll("[data-unit]")) {
      const [metric, imperial] = el.dataset.unit.split("|");
      el.textContent = us ? imperial : metric;
    }
  };

  /* Switching units carries the numbers over. */
  const convert = (toUs) => {
    if (toUs === us) return;
    const swap = (names, factor) => {
      for (const n of names) {
        const v = num(n);
        if (field(n) && !Number.isNaN(v)) field(n).value = String(Math.round(v * factor * 10) / 10);
      }
    };
    swap(["neck", "waist", "hip"], toUs ? 1 / 2.54 : 2.54);
    swap(["weight"], toUs ? 1 / 0.45359237 : 0.45359237);
    if (field("height")) {
      if (toUs && num("height") > 0) {
        const total = Math.round(num("height") / 2.54 * 2) / 2;
        field("feet").value = String(Math.floor(total / 12));
        field("inches").value = String(total % 12);
      } else if (!toUs && height() > 0) field("height").value = String(Math.round(height()));
    }
    us = toUs;
  };

  form.addEventListener("submit", (e) => e.preventDefault());
  form.addEventListener("input", (e) => {
    if (e.target.name === "units") convert(e.target.value === "us");
    sync();
    run();
  });
  form.hidden = false;
  sync();
  run();
}
