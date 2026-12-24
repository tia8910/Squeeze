package com.squeeze.core.nutrition

import com.squeeze.core.text.latinDigits
import kotlin.math.roundToInt

/** A food as it is eaten and logged, per 100 g. [each] is the weight of one, for things counted. */
data class Eatable(val name: String, val protein: Double, val carbs: Double, val fat: Double, val portion: Int, val each: Int? = null) {
    fun macros(grams: Int): Macros {
        val k = grams / 100.0
        return Macros(
            ((protein * 4 + carbs * 4 + fat * 9) * k).roundToInt(),
            (protein * k).roundToInt(), (carbs * k).roundToInt(), (fat * k).roundToInt(),
        )
    }
}

/**
 * One thing read from what the user typed.
 *
 * @param text the words it was read from
 * @param food null when nothing on the phone matches
 * @param sure false when it is a close match and the user should look at it
 */
data class ReadFood(val text: String, val food: Eatable?, val grams: Int, val sure: Boolean) {
    val macros: Macros? get() = food?.macros(grams)
}

/**
 * Reads a line such as "2 eggs and foul with bread" into foods and grams, on the phone.
 *
 * The line is split where people split it ("and", "with", a comma), a number and a unit are
 * taken off each part, and the words left are matched against the planner's foods, the
 * [FoodFinder] catalogue and the whole dishes here, with room for spelling. Amounts not given
 * are a usual portion. Dishes vary from kitchen to kitchen, so their numbers are averages.
 */
object FoodReader {
    private const val SURE = 0.88
    private const val MATCH = 0.64

    private fun d(name: String, p: Double, c: Double, f: Double, portion: Int, vararg also: String, each: Int? = null) =
        Eatable(name, p, c, f, portion, each) to also.toList()

    /** What people eat whole, per 100 g as served. */
    private val DISHES: List<Pair<Eatable, List<String>>> = listOf(
        d("Burger", 14.0, 18.0, 13.0, 220, "hamburger", "cheeseburger", "beef burger", "chicken burger", each = 220),
        d("Pizza", 11.0, 33.0, 10.0, 110, "margherita", "pepperoni pizza", each = 110),
        d("Shawarma wrap", 14.0, 18.0, 11.0, 250, "shawarma sandwich", "chicken wrap", "wrap", "kebab wrap", "doner", each = 250),
        d("Sandwich", 11.0, 26.0, 9.0, 180, "sub", "panini", "club sandwich", each = 180),
        d("Hot dog", 10.0, 22.0, 15.0, 150, "sausage roll", each = 150),
        d("Burrito", 9.0, 22.0, 8.0, 300, "quesadilla", "fajita", each = 300),
        d("Fried chicken", 21.0, 9.0, 15.0, 160, "kfc", "crispy chicken", "nuggets", "chicken nuggets", "broasted"),
        d("Lasagne", 9.0, 13.0, 8.0, 320, "lasagna", "macarona bechamel", "bechamel"),
        d("Pasta with meat sauce", 8.0, 17.0, 5.0, 350, "spaghetti bolognese", "bolognese", "pasta bolognese"),
        d("Pasta with cream sauce", 7.0, 18.0, 10.0, 350, "alfredo", "carbonara", "white sauce pasta"),
        d("Noodles", 5.0, 25.0, 2.5, 280, "indomie", "instant noodles", "pad thai", "stir fried noodles"),
        d("Fried rice", 5.0, 27.0, 6.0, 300, "biryani", "kabsa", "chicken rice", "mandi"),
        d("Sushi", 6.0, 28.0, 3.0, 200, "maki", "sushi rolls"),
        d("Curry", 9.0, 6.0, 8.0, 300, "chicken curry", "butter chicken", "tikka masala"),
        d("Soup", 3.0, 7.0, 2.0, 300, "vegetable soup", "chicken soup", "tomato soup"),
        d("Lentil soup", 5.0, 11.0, 2.0, 300, "shorbet ads", "شوربة عدس"),
        d("Molokhia", 3.0, 6.0, 3.0, 200, "mulukhiyah", "ملوخية"),
        d("Mahshi", 3.5, 18.0, 5.0, 250, "stuffed vegetables", "stuffed vine leaves", "dolma", "محشي"),
        d("Moussaka", 5.0, 8.0, 8.0, 250, "mesaqaa", "مسقعة"),
        d("Hawawshi", 13.0, 24.0, 15.0, 220, "حواوشي", each = 220),
        d("Salad", 1.2, 4.0, 0.3, 200, "green salad", "vegetables", "veggies", "side salad", "سلطة"),
        d("Caesar salad", 7.0, 6.0, 11.0, 280, "chicken salad", "chicken caesar salad"),
        d("Omelette", 11.0, 1.5, 13.0, 140, "omelet", "scrambled eggs", "fried eggs"),
        d("Pancakes", 6.0, 36.0, 9.0, 140, "pancake", "waffle", "waffles", "crepe"),
        d("Croissant", 8.0, 46.0, 21.0, 60, "pate", "danish pastry", each = 60),
        d("Doughnut", 5.0, 48.0, 23.0, 60, "donut", "donuts", each = 60),
        d("Cake", 5.0, 50.0, 17.0, 100, "slice of cake", "cupcake", "muffin"),
        d("Konafa", 6.0, 45.0, 20.0, 120, "kunafa", "basbousa", "baklava", "dessert", "كنافة", "بسبوسة"),
        d("Cookies", 6.0, 62.0, 24.0, 30, "biscuit", "biscuits", "cookie", "oreo", each = 15),
        d("Chocolate bar", 7.0, 57.0, 28.0, 45, "snickers", "milk chocolate", "kitkat", "twix", "mars", each = 45),
        d("Ice cream", 3.5, 24.0, 11.0, 120, "gelato", "sundae"),
        d("Crisps", 6.0, 53.0, 34.0, 40, "potato chips", "doritos", "chipsy", "popcorn"),
        d("Protein bar", 30.0, 38.0, 12.0, 60, "energy bar", each = 60),
        d("Cola", 0.0, 10.6, 0.0, 330, "coke", "pepsi", "soda", "soft drink", "sprite", "fanta", each = 330),
        d("Diet cola", 0.0, 0.0, 0.0, 330, "coke zero", "diet coke", "pepsi max", "diet soda", each = 330),
        d("Orange juice", 0.7, 10.0, 0.2, 250, "juice", "fresh juice", "apple juice", "smoothie", "عصير"),
        d("Latte", 3.2, 5.0, 3.2, 300, "cappuccino", "flat white", "coffee with milk", "mocha", "iced latte"),
        d("Coffee", 0.1, 0.0, 0.0, 240, "black coffee", "espresso", "americano", "tea", "green tea", "قهوة", "شاي"),
        d("Sugar", 0.0, 100.0, 0.0, 8, "teaspoon of sugar", "سكر"),
        d("Jam", 0.4, 65.0, 0.1, 20, "marmalade", "مربى"),
        d("Mayonnaise", 1.0, 1.0, 75.0, 15, "mayo"),
        d("Ketchup", 1.0, 26.0, 0.1, 15, "bbq sauce", "sauce"),
        d("Pickles", 0.5, 2.0, 0.2, 40, "torshi", "طرشي"),
        // The foods the meal scan can also name, and people type as often.
        d("Pork", 27.0, 0.0, 13.0, 150, "pork chop", "roast pork", "pulled pork"),
        d("Ribs", 22.0, 6.0, 20.0, 200, "bbq ribs", "spare ribs"),
        d("Bacon", 35.0, 1.5, 40.0, 25, "bacon strips"),
        d("Sausage", 14.0, 3.0, 26.0, 100, "sausages", "سجق"),
        d("Fried fish", 15.0, 13.0, 12.0, 180, "fish fingers", "battered fish"),
        d("Sashimi", 23.0, 0.0, 5.0, 120, "raw fish", "tuna tartare", "ceviche"),
        d("Egg whites", 11.0, 0.7, 0.2, 120, "egg white"),
        d("Shakshuka", 6.0, 5.0, 6.0, 250, "شكشوكة", "eggs with tomato"),
        d("Macaroni and cheese", 7.0, 20.0, 8.0, 250, "mac and cheese", "mac n cheese"),
        d("Risotto", 4.0, 20.0, 5.0, 300, "creamy rice"),
        d("Bagel", 10.0, 50.0, 1.6, 95, "bagels", each = 95),
        d("Garlic bread", 8.0, 42.0, 16.0, 60, "bruschetta"),
        d("Mashed potato", 2.0, 16.0, 4.0, 200, "mashed potatoes", "potato puree"),
        d("Broccoli", 2.8, 7.0, 0.4, 120, "بروكلي"),
        d("Cauliflower", 1.9, 5.0, 0.5, 120, "قرنبيط"),
        d("Brussels sprouts", 3.4, 8.0, 0.5, 120, "sprouts"),
        d("Carrots", 0.8, 9.0, 0.2, 100, "carrot", "جزر"),
        d("Green beans", 1.9, 7.5, 0.3, 120, "fasolia", "فاصوليا خضرا"),
        d("Spinach", 2.9, 3.6, 0.4, 120, "greens", "kale", "سبانخ"),
        d("Tomato", 0.9, 3.9, 0.2, 120, "tomatoes", "cherry tomatoes", "طماطم", each = 120),
        d("Cucumber", 0.7, 3.6, 0.1, 100, "celery", "خيار", each = 120),
        d("Bell pepper", 1.0, 6.0, 0.3, 100, "peppers", "capsicum", "فلفل"),
        d("Mushrooms", 3.0, 4.0, 0.4, 80, "mushroom", "مشروم"),
        d("Courgette", 1.2, 3.5, 0.4, 120, "zucchini", "squash", "eggplant", "aubergine", "كوسة"),
        d("Beetroot", 1.7, 10.0, 0.2, 100, "beets", "بنجر"),
        d("Cabbage", 1.3, 6.0, 0.1, 100, "coleslaw", "كرنب"),
        d("Onion rings", 4.0, 38.0, 18.0, 100, "fried onion rings"),
        d("Greek salad", 3.5, 5.0, 8.0, 250, "caprese", "feta salad"),
        d("Guacamole", 2.0, 8.5, 14.0, 60, "avocado dip"),
        d("Melon", 0.8, 8.5, 0.2, 200, "cantaloupe", "honeydew", "كانتلوب", "شمام"),
        d("Tacos", 9.0, 20.0, 10.0, 200, "taco", each = 100),
        d("Nachos", 8.0, 36.0, 19.0, 200, "nachos with cheese"),
        d("Dumplings", 8.0, 25.0, 7.0, 150, "gyoza", "ravioli", "dim sum", each = 25),
        d("Spring rolls", 5.0, 28.0, 11.0, 120, "spring roll", "egg roll", each = 40),
        d("Samosa", 5.0, 30.0, 15.0, 120, "sambousek", "سمبوسك", each = 40),
        d("Bibimbap", 6.0, 17.0, 4.0, 450, "rice bowl", "poke bowl"),
        d("Creamy soup", 3.0, 7.0, 5.0, 300, "cream soup", "chowder", "mushroom soup"),
        d("Ramen", 5.0, 14.0, 4.0, 500, "pho", "noodle soup"),
        d("Cheesecake", 5.5, 26.0, 22.0, 120, "cheese cake"),
        d("Brownie", 5.0, 50.0, 20.0, 60, "chocolate cake", "brownies", each = 60),
        d("Apple pie", 2.4, 34.0, 11.0, 125, "pie", "fruit pie"),
        d("Pudding", 3.5, 20.0, 6.0, 150, "mousse", "creme brulee", "om ali", "rice pudding", "مهلبية"),
    )

    /** Usual portions where a plain guess by group would be wrong, and the weight of one. */
    private val PORTIONS = mapOf(
        "Eggs" to 100, "Whey protein" to 30, "Oats" to 60, "Wholegrain bread" to 70, "Olive oil" to 10, "Banana" to 120, "Apple" to 180,
        "Orange" to 150, "Avocado" to 100, "Cheese (cheddar)" to 30, "Chia seeds" to 15, "Peanut butter" to 20, "Milk" to 250, "Skimmed milk" to 250,
        "Koshary" to 450, "Ful medames" to 200, "Falafel (taameya)" to 90, "Hummus" to 60, "Baladi bread" to 90, "White toast" to 60, "Honey" to 20,
        "Dates" to 40, "Watermelon" to 300, "French fries" to 120, "Chicken shawarma" to 200, "Feteer" to 150, "Cornflakes" to 40, "Granola" to 50,
        "Rice cakes" to 18, "Dark chocolate" to 25, "Raisins" to 30, "Tahini" to 20, "Butter" to 10, "Ghee" to 10, "Kiri cheese" to 20, "Olives" to 30,
    )
    private val ONE = mapOf(
        "Eggs" to 50, "Banana" to 120, "Apple" to 180, "Orange" to 150, "Avocado" to 200, "Falafel (taameya)" to 30, "Baladi bread" to 90,
        "Wholegrain bread" to 35, "White toast" to 30, "Dates" to 8, "Rice cakes" to 9, "Kiwi" to 75, "Peach" to 150, "Pear" to 170, "Mango" to 200,
        "Guava" to 100, "Figs" to 50, "Apricot" to 35, "Kiri cheese" to 20, "Whey protein" to 30, "Tuna (canned)" to 120, "Potatoes" to 170, "Sweet potato" to 180,
    )
    private val MORE_NAMES = mapOf(
        "Eggs" to listOf("egg", "boiled egg", "boiled eggs"), "Chicken breast" to listOf("chicken", "grilled chicken", "chicken fillet"),
        "Rice (cooked)" to listOf("rice", "white rice"), "Wholegrain bread" to listOf("brown bread", "brown toast"), "Baladi bread" to listOf("bread", "aish", "loaf", "pitta"),
        "Greek yogurt (0%)" to listOf("greek yogurt", "greek yoghurt"), "Whey protein" to listOf("whey", "protein shake", "shake", "protein powder"),
        "Tuna (canned)" to listOf("tuna"), "Oats" to listOf("oatmeal", "porridge"), "Wholewheat pasta (cooked)" to listOf("brown pasta"),
        "Lentils (cooked)" to listOf("lentils"), "Chickpeas (cooked)" to listOf("chickpeas"), "Quinoa (cooked)" to listOf("quinoa"), "Tofu (firm)" to listOf("tofu"),
        "White fish (cod)" to listOf("fish", "cod", "white fish", "grilled fish"), "Cheese (cheddar)" to listOf("cheese", "cheddar"), "Potatoes" to listOf("potato", "baked potato"),
        "Almonds" to listOf("nuts", "mixed nuts"), "Olive oil" to listOf("oil"), "Falafel (taameya)" to listOf("falafel"), "Lean beef" to listOf("beef", "meat", "steak"),
        "Berries" to listOf("blueberries", "raspberries"),
    )

    private class Entry(val food: Eatable, val names: List<String>)

    private fun portion(name: String, group: FoodGroup): Int = PORTIONS[name] ?: when (group) {
        FoodGroup.MEAT_POULTRY, FoodGroup.FISH_SEAFOOD -> 150
        FoodGroup.DAIRY_EGGS -> 150
        FoodGroup.PLANT_PROTEIN, FoodGroup.GRAINS -> 200
        FoodGroup.STARCHY_VEG -> 200
        FoodGroup.FRUIT -> 150
        FoodGroup.NUTS_SEEDS -> 30
        FoodGroup.FATS -> 15
    }

    private val fixed: List<Entry> by lazy {
        // The app's own foods first, so on a tie "beef" is the one with micronutrients.
        FoodLibrary.ALL.map(::entry) +
            FoodFinder.CATALOG.filter { c -> FoodLibrary.ALL.none { it.name == c.name } }.map { c ->
                Entry(
                    Eatable(c.name, c.protein, c.carbs, c.fat, portion(c.name, c.group), ONE[c.name]),
                    (listOf(c.name, c.name.substringBefore(" (")) + c.aliases + MORE_NAMES[c.name].orEmpty() + ARABIC_FOODS[c.name].orEmpty()).map(FoodFinder::normalise).distinct(),
                )
            } +
            DISHES.map { (food, also) -> Entry(food, (listOf(food.name) + also + ARABIC_FOODS[food.name].orEmpty()).map(FoodFinder::normalise)) }
    }

    private fun entry(f: Food) = Entry(
        Eatable(f.name, f.protein, f.carbs, f.fat, portion(f.name, f.group), ONE[f.name]),
        (listOf(f.name, f.name.substringBefore(" (")) + MORE_NAMES[f.name].orEmpty() + ARABIC_FOODS[f.name].orEmpty()).map(FoodFinder::normalise).distinct(),
    )

    private val NUMBERS = mapOf(
        "a" to 1.0, "an" to 1.0, "one" to 1.0, "two" to 2.0, "three" to 3.0, "four" to 4.0, "five" to 5.0, "six" to 6.0,
        "half" to 0.5, "quarter" to 0.25, "couple" to 2.0, "dozen" to 12.0,
        "واحد" to 1.0, "واحدة" to 1.0, "اثنان" to 2.0, "اثنين" to 2.0, "ثلاث" to 3.0, "ثلاثة" to 3.0, "أربع" to 4.0, "أربعة" to 4.0,
        "خمس" to 5.0, "خمسة" to 5.0, "ست" to 6.0, "ستة" to 6.0, "نصف" to 0.5, "نص" to 0.5, "ربع" to 0.25,
    )
    private val UNITS = mapOf(
        "g" to 1.0, "gr" to 1.0, "gm" to 1.0, "gram" to 1.0, "grams" to 1.0, "ml" to 1.0, "kg" to 1000.0, "kilo" to 1000.0, "l" to 1000.0, "oz" to 28.0,
        "cup" to 200.0, "cups" to 200.0, "bowl" to 300.0, "bowls" to 300.0, "glass" to 250.0, "glasses" to 250.0, "mug" to 300.0,
        "tbsp" to 15.0, "tablespoon" to 15.0, "tablespoons" to 15.0, "spoon" to 15.0, "spoons" to 15.0, "tsp" to 5.0, "teaspoon" to 5.0, "teaspoons" to 5.0,
        "handful" to 30.0,
        "غ" to 1.0, "جم" to 1.0, "جرام" to 1.0, "غرام" to 1.0, "جراما" to 1.0, "غراما" to 1.0, "غرامًا" to 1.0, "جرامات" to 1.0, "غرامات" to 1.0, "مل" to 1.0,
        "كيلو" to 1000.0, "كجم" to 1000.0, "كغ" to 1000.0, "لتر" to 1000.0, "كوب" to 200.0, "أكواب" to 200.0, "كوبين" to 400.0, "كوبان" to 400.0,
        "طبق" to 300.0, "وعاء" to 300.0, "كأس" to 250.0, "ملعقة" to 15.0, "ملاعق" to 15.0, "معلقة" to 15.0, "ملعقتين" to 30.0, "ملعقتان" to 30.0,
        "حفنة" to 30.0,
    )
    private val SMALL_TALK = setOf(
        "i", "ate", "had", "of", "the", "some", "my", "for", "lunch", "dinner", "breakfast", "just", "plate", "plates", "piece", "pieces", "slice", "slices",
        "portion", "serving", "servings", "scoop", "scoops", "can", "grilled", "boiled", "fresh", "homemade", "small", "medium", "big", "large", "extra", "x",
        "أكلت", "تناولت", "على", "من", "قطعة", "قطع", "شريحة", "شرائح", "حبة", "حبات", "صغير", "صغيرة", "كبير", "كبيرة", "متوسط", "متوسطة", "طازج", "طازجة",
    )
    private val SPLIT = Regex("""\s*(?:[,+&;\n]|\band\b|\bwith\b|\bplus\b|\bthen\b)\s*""")

    /** In Arabic "and" is one letter joined to the next word: "بيض وخبز". Words that only begin with it stay whole. */
    private val ARABIC_SPLIT = Regex("\\s*[،؛]\\s*|\\s+(?:مع|ثم)\\s+|\\s+و\\s*(?=[\u0621-\u064A]{2})(?!اي(?:\\s|$)|رق|اف|احد|عاء|جبة)")
    private val ARABIC_DUAL = Regex("^([\u0621-\u064A]{3,})ت(?:ين|ان)$")
    private val DIGIT_UNIT = Regex("(\\d)([a-z\u0621-\u064A])")

    /** The food called exactly [name], as the meal scan names it. */
    fun named(name: String): Eatable? = (FoodLibrary.custom.map(::entry) + fixed).firstOrNull { it.food.name == name }?.food

    fun read(line: String): List<ReadFood> =
        line.latinDigits().lowercase().replace("½", " half ").split(SPLIT).flatMap { it.split(ARABIC_SPLIT) }.map { it.trim() }.filter { it.isNotEmpty() }.take(12).map(::part)

    private fun part(text: String): ReadFood {
        var count: Double? = null
        var unit: Double? = null
        var size = 1.0
        val words = mutableListOf<String>()
        for (w in text.replace(DIGIT_UNIT, "$1 $2").split(' ', '\t').filter { it.isNotBlank() }) {
            // "بيضتين" is two eggs in one word.
            val pair = if (w in UNITS || w in NUMBERS) null else ARABIC_DUAL.matchEntire(w)?.groupValues?.get(1)
            if (pair != null && count == null) {
                count = 2.0
                words += pair + "ة"
                continue
            }
            val number = w.trim('.').toDoubleOrNull() ?: if (w == "1/2") 0.5 else if (w == "1/4") 0.25 else null
            when {
                number != null -> if (count == null) count = number
                // "half a banana": the first number word counts and the next is only grammar.
                w in NUMBERS -> if (count == null) count = NUMBERS.getValue(w)
                w in UNITS && unit == null -> unit = UNITS.getValue(w)
                w in SMALL_TALK -> size = when (w) { "small", "صغير", "صغيرة" -> 0.7; "big", "large", "extra", "كبير", "كبيرة" -> 1.4; else -> size }
                else -> words += w
            }
        }
        // Words that are small talk alone can be the food itself ("grilled" is not, "plate" is not).
        val query = FoodFinder.normalise(words.joinToString(" "))
        val match = if (query.length < 2) null else match(query)
        val food = match?.first ?: return ReadFood(text, null, 0, sure = false)
        val u = unit
        val n = (count ?: 1.0).coerceIn(0.1, 5000.0)
        val grams = when {
            u != null -> n * u
            // A bare big number is grams: "150 chicken".
            count != null && n >= 25 -> n
            count != null && food.each != null -> n * food.each * size
            count != null -> n * food.portion * size
            else -> food.portion * size
        }
        return ReadFood(text, food, ((grams / 5).roundToInt() * 5).coerceIn(5, 3000), match.second >= SURE)
    }

    private fun match(query: String): Pair<Eatable, Double>? {
        val forms = listOf(query, query.removeSuffix("s"), query + "s").distinct()
        var best: Eatable? = null
        var bestScore = MATCH
        var bestLength = 0
        // Foods the user added come first: they named them themselves.
        for (e in FoodLibrary.custom.map(::entry) + fixed) for (name in e.names) {
            val s = forms.maxOf { FoodFinder.score(it, name) }
            if (s > bestScore || (s == bestScore && s > MATCH && s < 1.0 && name.length > bestLength)) {
                best = e.food
                bestScore = s
                bestLength = name.length
            }
        }
        return best?.let { it to bestScore }
    }
}
