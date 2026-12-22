/*
 * The app's own formulas for the free calculators, kept equal to core:
 *   bodycomp/BodyFatCalculator.kt (navy), bodycomp/ReferenceBands.kt (bands, FFMI),
 *   workout/Workouts.kt (estimatedOneRepMax), nutrition/NutritionPlanner.kt (plan).
 * Metric in, metric out. formulas_test.ts holds the numbers. Runs in the visitor's browser only.
 */

/** Hodgdon and Beckett tape equations. Centimetres. Null when the tape numbers cannot be a body. */
export function navyBodyFat({ female, heightCm, neckCm, waistCm, hipCm = 0 }) {
  const girth = female ? waistCm + hipCm - neckCm : waistCm - neckCm;
  if (!(girth > 0) || !(heightCm > 0) || !(neckCm > 0) || (female && !(hipCm > 0))) return null;
  const bf = female
    ? 495 / (1.29579 - 0.35004 * Math.log10(girth) + 0.221 * Math.log10(heightCm)) - 450
    : 495 / (1.0324 - 0.19077 * Math.log10(girth) + 0.15456 * Math.log10(heightCm)) - 450;
  return bf >= 2 && bf <= 70 ? bf : null;
}

/** Upper edges of essential, athletic, fitness and average. They rise 0.1 a year from 30 to 70. */
export function bodyFatBounds(female, age) {
  const drift = Math.min(40, Math.max(0, age - 30)) * 0.1;
  return female ? [13, 20 + drift, 24 + drift, 31 + drift] : [5, 13 + drift, 17 + drift, 24 + drift];
}

export function bodyFatBand(percent, female, age) {
  const [essential, athletic, fitness, average] = bodyFatBounds(female, age);
  if (percent < essential) return "Below essential";
  if (percent <= athletic) return "Athletic";
  if (percent <= fitness) return "Fitness";
  if (percent <= average) return "Average";
  return "Above average";
}

/** Fat free mass index, and the same figure adjusted to a height of 1.80 m. */
export function ffmi({ heightCm, weightKg, bodyFat }) {
  if (!(heightCm > 0) || !(weightKg > 0) || !(bodyFat >= 2 && bodyFat <= 70)) return null;
  const lean = weightKg * (1 - bodyFat / 100);
  const m = heightCm / 100;
  const value = lean / (m * m);
  return { lean, value, adjusted: value + 6.1 * (1.8 - m) };
}

export function ffmiBand(value, female) {
  const [a, b, c, d] = female ? [14, 16, 18, 21] : [18, 20, 22, 25];
  if (value < a) return "Below average";
  if (value < b) return "Average";
  if (value < c) return "Above average";
  if (value < d) return "Well trained";
  return "Exceptional, check your inputs";
}

/** Epley. Reps count up to 12, past which the formula overshoots. */
export function oneRepMax(weight, reps) {
  if (!(weight > 0) || !(reps >= 1)) return null;
  return reps <= 1 ? weight : weight * (1 + Math.min(reps, 12) / 30);
}

/**
 * The smallest gap between two readings that is bigger than the method's own scatter: 95 percent
 * confidence for the difference of two readings, 1.96 times root two times the scatter.
 */
export function realChange(scatter) {
  return 1.96 * Math.SQRT2 * scatter;
}

/**
 * Calories and macros the way the app starts a plan, before it learns from the weight trend.
 * @param {{female: boolean, age: number, heightCm: number, weightKg: number, bodyFat?: number | null, days: number, goal: string}} body
 */
export function macros({ female, age, heightCm, weightKg: w, bodyFat = null, days, goal }) {
  if (!(age >= 13 && age <= 100) || !(heightCm >= 120 && heightCm <= 230) || !(w >= 30 && w <= 300)) return null;
  const teen = age < 18;
  const bf = bodyFat !== null && bodyFat >= 3 && bodyFat <= 60 ? bodyFat : null;
  const m = heightCm / 100;
  const measured = bf === null ? null : w * (1 - bf / 100);
  const rest = measured === null
    ? 10 * w + 6.25 * heightCm - 5 * age + (female ? -161 : 5)
    : 370 + 21.6 * measured;
  const burn = rest * (1.35 + 0.05 * days);
  const offset = female ? 8 : 0;

  // Kilos a week. Loss slows as you get leaner, and stops for teens, low weight or the lean end.
  let rate = 0;
  let held = false;
  if (goal === "lose") {
    if (teen || w / (m * m) < 18.5 || (bf !== null && bf <= (female ? 18 : 10))) held = true;
    else rate = -w * (bf === null ? 0.007 : bf > 20 + offset ? 0.009 : bf > 12 + offset ? 0.007 : 0.005);
  } else if (goal === "build") {
    rate = 0.0015 * w * (!teen && bf !== null && bf > 20 + offset ? 0.4 : 1);
  }

  const boer = female ? 0.252 * w + 0.473 * heightCm - 48.3 : 0.407 * w + 0.267 * heightCm - 19.2;
  const lean = measured ?? Math.min(0.95 * w, Math.max(0.5 * w, boer));
  const available = (teen ? 45 : female ? 30 : 25) * lean + rest * 0.05 * days;
  const floor = Math.max(female ? 1200 : 1500, rest, available, teen ? burn : 0);
  const wanted = burn + rate * 7700 / 7;
  const calories = Math.round(Math.max(wanted, floor));

  const capped = Math.min(w, 27 * m * m);
  const perLean = goal === "lose" && !teen ? 2.7 : goal === "build" ? 2.2 : 2.5;
  const protein = teen ? 1.2 * capped : measured === null ? perLean * 0.85 * capped : perLean * measured;
  let fat = Math.max((goal === "lose" && !teen ? 0.7 : 0.8) * capped, 0.22 * calories / 9);
  let carbs = (calories - protein * 4 - fat * 9) / 4;
  if (carbs < 50) {
    fat = Math.max(0.2 * calories / 9, fat - (50 - carbs) * 4 / 9);
    carbs = Math.max(0, (calories - protein * 4 - fat * 9) / 4);
  }
  return {
    rest: Math.round(rest), burn: Math.round(burn), calories, protein: Math.round(protein),
    carbs: Math.round(carbs), fat: Math.round(fat), rate, held, teen, floored: wanted < floor - 1,
  };
}
