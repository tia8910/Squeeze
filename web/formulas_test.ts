import { bodyFatBand, ffmi, macros, navyBodyFat, oneRepMax, realChange } from "./static/formulas.js";

/** The calculators must give what the app gives: values worked out from core's own equations. */
function near(got: number | null | undefined, want: number, slack = 0.05) {
  if (got === null || got === undefined || Math.abs(got - want) > slack) throw new Error(`expected ${want}, got ${got}`);
}
function same(got: unknown, want: unknown) {
  if (got !== want) throw new Error(`expected ${want}, got ${got}`);
}
const man = { female: false, age: 30, heightCm: 180, weightKg: 80, bodyFat: 20 as number | null, days: 3, goal: "lose" };

Deno.test("tape body fat", () => {
  near(navyBodyFat({ female: false, heightCm: 180, neckCm: 38, waistCm: 85 }), 16.1);
  const woman = 495 / (1.29579 - 0.35004 * Math.log10(70 + 98 - 32) + 0.221 * Math.log10(165)) - 450;
  near(navyBodyFat({ female: true, heightCm: 165, neckCm: 32, waistCm: 70, hipCm: 98 }), woman, 0.001);
  same(navyBodyFat({ female: false, heightCm: 180, neckCm: 40, waistCm: 38 }), null);
  same(navyBodyFat({ female: true, heightCm: 165, neckCm: 32, waistCm: 70, hipCm: NaN }), null);
  same(navyBodyFat({ female: false, heightCm: NaN, neckCm: 38, waistCm: 85 }), null);
});

Deno.test("bands move with age", () => {
  same(bodyFatBand(17.5, false, 30), "Average");
  same(bodyFatBand(17.5, false, 40), "Fitness");
  same(bodyFatBand(4, false, 30), "Below essential");
  same(bodyFatBand(33, true, 25), "Above average");
});

Deno.test("FFMI, one rep max and real change", () => {
  near(ffmi({ heightCm: 180, weightKg: 80, bodyFat: 15 })?.value, 21.0);
  near(oneRepMax(80, 8), 101.33);
  near(oneRepMax(80, 20), 112);
  same(oneRepMax(80, 1), 80);
  near(realChange(0.6), 1.66, 0.01);
});

Deno.test("macros follow the app's plan", () => {
  const r = macros(man)!;
  same(r.rest, 1752);
  same(r.burn, 2629);
  near(r.rate, -0.56, 0.001);
  same(r.calories, 2013);
  same(r.protein, 173);
  near(r.protein * 4 + r.carbs * 4 + r.fat * 9, r.calories, 8);
});

Deno.test("macros protect teens, light and lean people", () => {
  const teen = macros({ ...man, age: 15 })!;
  if (teen.rate !== 0 || teen.calories < teen.burn) throw new Error("a teen was put in a deficit");
  same(macros({ ...man, weightKg: 55, bodyFat: null })!.held, true);
  same(macros({ ...man, bodyFat: 8 })!.held, true);
  same(macros({ ...man, bodyFat: 10 })!.held, false);
  const small = macros({ ...man, female: true, weightKg: 50, heightCm: 160, bodyFat: 22, days: 0 })!;
  if (small.calories < 1200 || small.calories < small.rest) throw new Error("under the floor");
  same(macros({ ...man, age: 12 }), null);
});
