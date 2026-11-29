package com.squeeze.core.nutrition

import kotlin.math.max
import kotlin.math.min

/**
 * A food the finder knows, per 100 g as eaten, with the names people actually type for it.
 *
 * Values are rounded USDA FoodData Central figures, or for Egyptian dishes typical home
 * recipes: close enough to plan a meal around, not a food label.
 */
class ReferenceFood(
    val name: String,
    val group: FoodGroup,
    val protein: Double,
    val carbs: Double,
    val fat: Double,
    /** Other ways of writing it, English and Egyptian Arabic, matched as typed. */
    val aliases: List<String> = emptyList(),
)

/** What the finder made of a name: the food it matched, and how sure it is (0 to 1). */
data class FoodMatch(val reference: ReferenceFood, val confidence: Double)

/**
 * Finds a food the user typed, on the phone, in English or Arabic, and turns it into
 * something the meal planner can portion.
 *
 * Nothing is looked up online: the photographs-never-leave promise covers the food log as
 * well, and a typed name is enough to recognise the common foods people eat. What the
 * catalogue does not know, the user adds from the label ([fromLabel]).
 */
object FoodFinder {

    /** Below this a match is a guess, and the user is asked for the label instead. */
    const val MIN_CONFIDENCE = 0.6

    private val G = FoodGroup.MEAT_POULTRY
    private val F = FoodGroup.FISH_SEAFOOD
    private val D = FoodGroup.DAIRY_EGGS
    private val P = FoodGroup.PLANT_PROTEIN
    private val GR = FoodGroup.GRAINS
    private val S = FoodGroup.STARCHY_VEG
    private val FR = FoodGroup.FRUIT
    private val N = FoodGroup.NUTS_SEEDS
    private val O = FoodGroup.FATS

    val CATALOG: List<ReferenceFood> = listOf(
        // Meat & poultry
        ReferenceFood("Chicken thigh", G, 25.0, 0.0, 10.0, listOf("ورك فراخ", "اوراك فراخ", "chicken-leg", "thigh")),
        ReferenceFood("Whole chicken", G, 27.0, 0.0, 14.0, listOf("فراخ", "فرخة", "دجاج", "chicken")),
        ReferenceFood("Minced beef", G, 26.0, 0.0, 15.0, listOf("لحمة مفرومة", "مفروم", "ground-beef", "mince")),
        ReferenceFood("Beef steak", G, 26.0, 0.0, 12.0, listOf("ستيك", "steak", "بفتيك")),
        ReferenceFood("Kofta", G, 17.0, 4.0, 20.0, listOf("كفتة", "كفته", "kofta", "kofte")),
        ReferenceFood("Beef liver", G, 20.0, 4.0, 4.0, listOf("كبدة", "كبده", "liver")),
        ReferenceFood("Lamb", G, 25.0, 0.0, 21.0, listOf("ضاني", "لحمة ضاني", "lamb", "mutton")),
        ReferenceFood("Duck", G, 19.0, 0.0, 28.0, listOf("بط", "بطة", "duck")),
        ReferenceFood("Quail", G, 25.0, 0.0, 14.0, listOf("سمان", "quail")),
        ReferenceFood("Pigeon", G, 24.0, 0.0, 13.0, listOf("حمام", "pigeon", "squab")),
        ReferenceFood("Chicken shawarma", G, 20.0, 5.0, 10.0, listOf("شاورما فراخ", "شاورما", "shawarma")),
        ReferenceFood("Turkey slices", G, 18.0, 3.0, 3.0, listOf("لانشون رومي", "تركي سلايس", "deli-turkey")),
        ReferenceFood("Beef", G, 26.0, 0.0, 12.0, listOf("لحمة", "لحم", "لحم بقري", "beef", "meat")),
        // Fish & seafood
        ReferenceFood("Tilapia", F, 26.0, 0.0, 2.7, listOf("بلطي", "بلطى", "tilapia")),
        ReferenceFood("Sardines", F, 25.0, 0.0, 11.0, listOf("سردين", "sardine")),
        ReferenceFood("Mackerel", F, 19.0, 0.0, 14.0, listOf("ماكريل", "ماكاريل", "mackerel")),
        ReferenceFood("Sea bass", F, 24.0, 0.0, 2.6, listOf("قاروص", "levrek", "sea-bass", "seabass")),
        ReferenceFood("Calamari", F, 18.0, 3.0, 1.4, listOf("كاليماري", "سبيط", "squid", "calamari")),
        ReferenceFood("Crab", F, 19.0, 0.0, 1.5, listOf("كابوريا", "crab")),
        // Dairy & eggs
        ReferenceFood("White cheese (feta)", D, 14.0, 4.0, 21.0, listOf("جبنة بيضا", "جبنه بيضاء", "دمياطي", "اسطنبولي", "feta", "white-cheese")),
        ReferenceFood("Roumy cheese", D, 26.0, 2.0, 30.0, listOf("جبنة رومي", "رومي", "roumy", "romano")),
        ReferenceFood("Halloumi", D, 21.0, 2.0, 25.0, listOf("حلومي", "halloumi")),
        ReferenceFood("Mozzarella", D, 22.0, 2.0, 22.0, listOf("موتزاريلا", "موزاريلا", "mozzarella")),
        ReferenceFood("Labneh", D, 6.0, 4.0, 10.0, listOf("لبنة", "لبنه", "labneh", "labne")),
        ReferenceFood("Milk", D, 3.4, 5.0, 3.3, listOf("لبن", "حليب", "milk")),
        ReferenceFood("Skimmed milk", D, 3.4, 5.0, 0.1, listOf("لبن خالي الدسم", "لبن سكيمد", "skim-milk")),
        ReferenceFood("Yogurt", D, 3.5, 4.7, 3.3, listOf("زبادي", "زبادى", "yoghurt", "yogurt")),
        ReferenceFood("Kiri cheese", D, 7.0, 4.0, 22.0, listOf("جبنة كيري", "جبنة مثلثات", "cream-cheese", "كيري")),
        // Plant protein and Egyptian staples
        ReferenceFood("Ful medames", P, 8.0, 16.0, 4.0, listOf("فول", "فول مدمس", "فول مدمّس", "ful", "foul", "fava-beans")),
        ReferenceFood("Falafel (taameya)", P, 13.0, 32.0, 18.0, listOf("طعمية", "طعميه", "فلافل", "taameya", "falafel")),
        ReferenceFood("Koshary", P, 6.0, 30.0, 4.0, listOf("كشري", "كشرى", "koshary", "koshari")),
        ReferenceFood("Hummus", P, 8.0, 14.0, 10.0, listOf("حمص", "حمّص بطحينة", "hummus")),
        ReferenceFood("Black beans (cooked)", P, 9.0, 24.0, 0.5, listOf("فاصوليا سودا", "black-beans")),
        ReferenceFood("White beans (cooked)", P, 9.7, 25.0, 0.4, listOf("فاصوليا بيضا", "فاصوليا", "white-beans", "beans")),
        ReferenceFood("Edamame", P, 12.0, 9.0, 5.0, listOf("ايدامامي", "edamame")),
        ReferenceFood("Peanuts", P, 26.0, 16.0, 49.0, listOf("فول سوداني", "سوداني", "peanuts")),
        // Grains & bread
        ReferenceFood("Baladi bread", GR, 9.0, 52.0, 1.5, listOf("عيش بلدي", "عيش", "خبز بلدي", "pita", "baladi")),
        ReferenceFood("White toast", GR, 9.0, 49.0, 3.0, listOf("عيش توست", "توست", "toast", "white-bread")),
        ReferenceFood("Rice with vermicelli", GR, 3.0, 30.0, 3.0, listOf("رز بالشعرية", "رز بشعرية", "rice-vermicelli")),
        ReferenceFood("White pasta (cooked)", GR, 5.8, 31.0, 0.9, listOf("مكرونة", "مكرونه", "باستا", "pasta", "macaroni")),
        ReferenceFood("Bulgur (cooked)", GR, 3.1, 19.0, 0.2, listOf("برغل", "bulgur")),
        ReferenceFood("Freekeh (cooked)", GR, 4.0, 22.0, 0.5, listOf("فريك", "freekeh")),
        ReferenceFood("Couscous (cooked)", GR, 3.8, 23.0, 0.2, listOf("كسكسي", "كسكس", "couscous")),
        ReferenceFood("Feteer", GR, 7.0, 45.0, 25.0, listOf("فطير", "فطير مشلتت", "feteer")),
        ReferenceFood("Cornflakes", GR, 7.0, 84.0, 0.4, listOf("كورن فليكس", "cornflakes", "cereal")),
        ReferenceFood("Granola", GR, 10.0, 64.0, 20.0, listOf("جرانولا", "granola")),
        ReferenceFood("Rice cakes", GR, 8.0, 82.0, 3.0, listOf("رايس كيك", "rice-cake", "rice-cakes")),
        ReferenceFood("Brown rice (cooked)", GR, 2.6, 23.0, 0.9, listOf("رز بني", "brown-rice")),
        ReferenceFood("Honey", GR, 0.3, 82.0, 0.0, listOf("عسل", "عسل نحل", "honey")),
        // Potatoes & starchy veg
        ReferenceFood("Sweet corn", S, 3.4, 21.0, 1.5, listOf("ذرة", "درة", "corn")),
        ReferenceFood("Peas", S, 5.4, 14.0, 0.4, listOf("بسلة", "بسله", "peas")),
        ReferenceFood("Taro", S, 0.5, 35.0, 0.1, listOf("قلقاس", "taro")),
        ReferenceFood("French fries", S, 3.4, 41.0, 15.0, listOf("بطاطس محمرة", "فرايز", "fries", "chips")),
        // Fruit
        ReferenceFood("Dates", FR, 2.5, 75.0, 0.4, listOf("بلح", "تمر", "dates")),
        ReferenceFood("Mango", FR, 0.8, 15.0, 0.4, listOf("مانجا", "مانجو", "mango")),
        ReferenceFood("Guava", FR, 2.6, 14.0, 1.0, listOf("جوافة", "جوافه", "guava")),
        ReferenceFood("Watermelon", FR, 0.6, 7.6, 0.2, listOf("بطيخ", "watermelon")),
        ReferenceFood("Grapes", FR, 0.7, 18.0, 0.2, listOf("عنب", "grapes")),
        ReferenceFood("Strawberries", FR, 0.7, 7.7, 0.3, listOf("فراولة", "فراوله", "strawberry")),
        ReferenceFood("Figs", FR, 0.8, 19.0, 0.3, listOf("تين", "figs")),
        ReferenceFood("Pomegranate", FR, 1.7, 19.0, 1.2, listOf("رمان", "pomegranate")),
        ReferenceFood("Raisins", FR, 3.0, 79.0, 0.5, listOf("زبيب", "raisins")),
        ReferenceFood("Pineapple", FR, 0.5, 13.0, 0.1, listOf("اناناس", "pineapple")),
        ReferenceFood("Kiwi", FR, 1.1, 15.0, 0.5, listOf("كيوي", "kiwi")),
        ReferenceFood("Pear", FR, 0.4, 15.0, 0.1, listOf("كمثرى", "pear")),
        ReferenceFood("Peach", FR, 0.9, 10.0, 0.3, listOf("خوخ", "peach")),
        ReferenceFood("Apricot", FR, 1.4, 11.0, 0.4, listOf("مشمش", "apricot")),
        // Nuts & seeds
        ReferenceFood("Cashews", N, 18.0, 30.0, 44.0, listOf("كاجو", "cashew")),
        ReferenceFood("Pistachios", N, 20.0, 28.0, 45.0, listOf("فستق", "فسدق", "pistachio")),
        ReferenceFood("Hazelnuts", N, 15.0, 17.0, 61.0, listOf("بندق", "hazelnut")),
        ReferenceFood("Sunflower seeds", N, 21.0, 20.0, 51.0, listOf("لب سوري", "لب", "sunflower-seeds")),
        ReferenceFood("Pumpkin seeds", N, 30.0, 11.0, 49.0, listOf("لب أبيض", "pumpkin-seeds")),
        ReferenceFood("Flax seeds", N, 18.0, 29.0, 42.0, listOf("بذر كتان", "كتان", "flax")),
        ReferenceFood("Tahini", N, 17.0, 21.0, 54.0, listOf("طحينة", "طحينه", "tahini")),
        // Oils, avocado & cheese
        ReferenceFood("Butter", O, 0.9, 0.1, 81.0, listOf("زبدة", "زبده", "butter")),
        ReferenceFood("Ghee", O, 0.0, 0.0, 100.0, listOf("سمنة", "سمنه", "سمن بلدي", "ghee")),
        ReferenceFood("Olives", O, 0.8, 6.0, 11.0, listOf("زيتون", "olives")),
        ReferenceFood("Coconut oil", O, 0.0, 0.0, 100.0, listOf("زيت جوز الهند", "coconut-oil")),
        ReferenceFood("Dark chocolate", O, 8.0, 46.0, 43.0, listOf("شوكولاتة دارك", "شوكولاته", "dark-chocolate", "chocolate")),
    )

    /** The best match for what the user typed, or null when nothing is close enough. */
    fun find(query: String): FoodMatch? = matches(query).firstOrNull()

    /** Every match above [MIN_CONFIDENCE], best first, so the user can pick the right one. */
    fun matches(query: String, limit: Int = 4): List<FoodMatch> {
        val q = normalise(query)
        if (q.length < 2) return emptyList()
        return CATALOG
            .map { ref -> FoodMatch(ref, (listOf(ref.name) + ref.aliases).maxOf { score(q, normalise(it)) }) }
            .filter { it.confidence >= MIN_CONFIDENCE }
            .sortedByDescending { it.confidence }
            .take(limit)
    }

    /**
     * A food already in the app that matches what was typed, in English or as the app shows
     * it ([shownAs], the translated name), so typing "صدور فراخ" ticks the chicken breast
     * already there instead of adding a copy.
     */
    fun builtIn(query: String, shownAs: (String) -> String = { it }): Food? {
        val q = normalise(query)
        if (q.length < 2) return null
        return FoodLibrary.everything
            .map { food -> food to max(score(q, normalise(food.name)), score(q, normalise(shownAs(food.name)))) }
            .filter { it.second >= BUILT_IN_CONFIDENCE }
            .maxByOrNull { it.second }
            ?.first
    }

    /** Stricter than the catalogue: a near miss should offer the catalogue, not tick a lookalike. */
    private const val BUILT_IN_CONFIDENCE = 0.85

    /** A planner food from a catalogue match, under the catalogue's own name. */
    fun toFood(reference: ReferenceFood): Food =
        build(reference.name, reference.group, reference.protein, reference.carbs, reference.fat)

    /**
     * A planner food from the numbers on a label, per 100 g. Null when the numbers cannot be
     * a food: negative, or more than 100 g of macros in 100 g.
     */
    fun fromLabel(name: String, group: FoodGroup, protein: Double, carbs: Double, fat: Double): Food? {
        val clean = name.trim()
        if (clean.isEmpty()) return null
        if (listOf(protein, carbs, fat).any { !it.isFinite() || it < 0 }) return null
        if (protein + carbs + fat <= 0.5 || protein + carbs + fat > 100.5) return null
        return build(clean, group, protein, carbs, fat)
    }

    /**
     * What a food is in a meal follows from where its calories come from, and when it is
     * eaten follows from its group — the same rules the built-in foods were written to.
     */
    fun build(name: String, group: FoodGroup, protein: Double, carbs: Double, fat: Double): Food {
        val role = when {
            fat * 9 >= protein * 4 && fat * 9 >= carbs * 4 -> FoodRole.FAT
            protein * 4 >= carbs * 4 -> FoodRole.PROTEIN
            else -> FoodRole.CARB
        }
        val main = setOf(MealSlot.LUNCH, MealSlot.DINNER)
        val slots = when (group) {
            FoodGroup.MEAT_POULTRY, FoodGroup.FISH_SEAFOOD -> main + MealSlot.AROUND_TRAINING
            FoodGroup.DAIRY_EGGS, FoodGroup.FRUIT, FoodGroup.NUTS_SEEDS -> setOf(MealSlot.BREAKFAST, MealSlot.AROUND_TRAINING)
            FoodGroup.PLANT_PROTEIN, FoodGroup.STARCHY_VEG -> main + MealSlot.BREAKFAST
            FoodGroup.GRAINS -> main + MealSlot.BREAKFAST + MealSlot.AROUND_TRAINING
            FoodGroup.FATS -> setOf(MealSlot.BREAKFAST, MealSlot.LUNCH, MealSlot.DINNER)
        }
        // A portion cap that keeps the solver sensible: pure fats in spoonfuls, dense snacks
        // in handfuls, everything else in plates.
        val maxGrams = when {
            fat >= 70 -> 25
            fat >= 40 || carbs >= 70 -> 60
            role == FoodRole.FAT -> 120
            else -> 400
        }
        return Food(name, group, role, slots, protein, carbs, fat, maxGrams = maxGrams)
    }

    /** Typed text made comparable: case, Arabic letter variants and the article folded away. */
    fun normalise(text: String): String {
        val folded = buildString {
            for (ch in text.trim().lowercase()) {
                when (ch) {
                    'أ', 'إ', 'آ', 'ٱ' -> append('ا')
                    'ة' -> append('ه')
                    'ى' -> append('ي')
                    'ؤ' -> append('و')
                    'ئ' -> append('ي')
                    in 'ً'..'ْ', 'ـ' -> Unit // harakat and tatweel
                    else -> if (ch.isLetterOrDigit() || ch == ' ') append(ch) else append(' ')
                }
            }
        }
        return folded.split(' ')
            .filter { it.isNotBlank() }
            .joinToString(" ") { word -> if (word.startsWith("ال") && word.length > 4) word.drop(2) else word }
    }

    /** How alike two normalised names are, 0 to 1. */
    fun score(query: String, name: String): Double {
        if (query == name) return 1.0
        if (name.isEmpty()) return 0.0
        // A whole word of the name typed, or the name inside a longer query ("2 baladi bread").
        val qWords = query.split(' ')
        val nWords = name.split(' ')
        if (name.length >= 3 && (" $query ").contains(" $name ")) return 0.9
        if (query.length >= 3 && (" $name ").contains(" $query ")) return 0.85
        val shared = qWords.count { it in nWords }
        val overlap = shared.toDouble() / max(qWords.size, nWords.size)
        val edit = 1.0 - levenshtein(query, name).toDouble() / max(query.length, name.length)
        return max(overlap * 0.8, edit)
    }

    private fun levenshtein(a: String, b: String): Int {
        var prev = IntArray(b.length + 1) { it }
        for (i in a.indices) {
            val cur = IntArray(b.length + 1)
            cur[0] = i + 1
            for (j in b.indices) {
                cur[j + 1] = min(min(cur[j] + 1, prev[j + 1] + 1), prev[j] + if (a[i] == b[j]) 0 else 1)
            }
            prev = cur
        }
        return prev[b.length]
    }
}
