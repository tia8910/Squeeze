# How the meal scan was built and measured

The scan names foods with the image model the app already carries, and weighs them by the area
they cover at the scale the plate gives. Nothing leaves the phone.

1. `PlateCutter` finds the plate near the user's ring, takes the food off the china, and one food
   from the next.
2. Each patch is looked at twice and named against `clip_food.json` (`teach.py` writes it).
3. `MealReader` turns area into grams with `LOAD` in `../food_prompts.py`: grams that cover 50 cm2,
   the median over weighed training plates for the foods that have them, set by hand from those for
   the rest.
4. What the user corrects is kept as numbers on the phone and outranks the model.

## Results

The app's own Kotlin, with the compressed model the phone runs, on 279 test plates of Nutrition5k
that taught it nothing. The plate's place came from the depth image, standing in for the ring.

| | whole plate in the ring (64) | food past the rim (169) |
|---|---|---|
| grams, typical error | 17% | 39% |
| calories, typical error | 28% | 54% |
| calories, mean error | 69 kcal | 179 kcal |

Names, by weight of food: right first time 73%, among the four offered 95%. When it says it is
sure (39% of names) it is right 91% of the time.

On 1,056 photos of whole dishes from Food-101: right first time 66%, in the first three 83%. The
uncompressed model gets 71% and 88%; the difference is the 4-bit weights, which the body scan is
calibrated on and are therefore left alone.

So the screen asks for a retake when food crosses a tenth of the rim, asks "is it this?" below 80%,
and always shows the grams as something to correct.

Not measured: real kitchens, other cameras than the lab's, patterned or dark plates, bowls, and
the foods whose weight was set by hand. White food on white china is found by its grain.

## Data

- **Nutrition5k**, Google Research, CC BY 4.0: teaching (training plates) and testing (test plates).
- **Food-101**: testing only. Its photos carry no licence for reuse, so nothing is learnt from them.

`clip_io.py` needs the two files `../embed_prompts.py` and `../prepare_clip.py` fetch, and
`bpe_simple_vocab_16e6.txt.gz` from the open_clip_torch wheel, in `~/.cache/squeeze`.
