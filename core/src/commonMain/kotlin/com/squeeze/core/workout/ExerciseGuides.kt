package com.squeeze.core.workout

/** How to do one move: the steps in order and the mistakes to watch for. */
data class ExerciseHowTo(val how: List<String>, val mistakes: List<String>)

/**
 * A how-to for every exercise the app prescribes, so a guide always explains the move even
 * when it has no demo of its own. Names match the exercise library and the power drills; a
 * name not listed gets the guide for its kind of move, read from the name.
 */
object ExerciseGuides {

    private fun g(how: String, mistakes: String) = ExerciseHowTo(how.split("|"), mistakes.split("|"))

    /** Every exercise that has a guide of its own. */
    val names: Set<String> get() = byName.keys

    private val byName: Map<String, ExerciseHowTo> = mapOf(
        // ── Chest ──
        "Barbell Bench Press" to g(
            "Lie with your eyes under the bar, feet flat, shoulder blades pulled back and down.|Grip a little wider than your shoulders and lower the bar to your lower chest, elbows about 45 degrees out.|Press up and slightly back over your shoulders until your arms are straight.",
            "Bouncing the bar off your chest.|Flaring the elbows straight out to the sides.",
        ),
        "Incline Dumbbell Press" to g(
            "Set the bench to about 30 degrees and sit back with a dumbbell on each thigh.|Kick them up, then lower them to the sides of your upper chest with elbows slightly tucked.|Press up and in until the dumbbells nearly touch over your chest.",
            "Setting the bench too steep, which turns it into a shoulder press.|Letting the dumbbells drift too low and wide.",
        ),
        "Cable Fly" to g(
            "Set the handles at chest height, step forward and stagger your feet.|With a soft bend in the elbows, open your arms wide until you feel a stretch across your chest.|Hug the handles together in front of you and squeeze for a second.",
            "Bending the elbows into a press.|Going so wide the shoulders take the strain.",
        ),
        "Dumbbell Bench Press" to g(
            "Lie flat with a dumbbell in each hand over your chest, feet planted.|Lower them to the sides of your chest, elbows about 45 degrees out.|Press back up until your arms are straight and the dumbbells are over your shoulders.",
            "Letting the dumbbells crash together at the top.|Lifting your hips off the bench.",
        ),
        "Smith Machine Bench Press" to g(
            "Set the bench so the bar comes down over your lower chest.|Unrack, lower under control to just above your chest.|Press up to straight arms and keep your shoulder blades pinned back.",
            "Placing the bench where the bar lands on your neck or belly.|Locking out hard and relaxing at the top.",
        ),
        "Push-Up" to g(
            "Hands under your shoulders, body in one straight line from head to heels.|Lower your chest to a fist above the floor, elbows angled back.|Push the floor away until your arms are straight.",
            "Hips sagging or piking up.|Only going halfway down.",
        ),
        // ── Back ──
        "Barbell Row" to g(
            "Hinge at the hips with a flat back, chest over the bar, knees soft.|Pull the bar to your lower ribs, driving the elbows back.|Lower it under control to straight arms.",
            "Standing up as you pull.|Rounding the lower back.",
        ),
        "Lat Pulldown" to g(
            "Sit with thighs under the pads and grip a little wider than your shoulders.|Lean back slightly and pull the bar to your upper chest, elbows down and back.|Let it rise slowly until your arms are straight.",
            "Pulling the bar behind your neck.|Leaning far back and swinging.",
        ),
        "Seated Cable Row" to g(
            "Sit tall with knees soft and arms straight in front.|Pull the handle to your belly, squeezing your shoulder blades together.|Return slowly, letting your shoulders reach forward a little.",
            "Rocking the torso back and forth.|Shrugging the shoulders up.",
        ),
        "Pull-Up" to g(
            "Hang from the bar, hands just wider than your shoulders, arms straight.|Pull your chest toward the bar until your chin clears it.|Lower all the way to straight arms under control.",
            "Half reps that stop short of straight arms.|Kicking the legs to get up.",
        ),
        "One-Arm Dumbbell Row" to g(
            "Put one hand and knee on a bench, back flat, dumbbell hanging in the other hand.|Pull the dumbbell to your hip, elbow close to your side.|Lower it until your arm is straight.",
            "Twisting the torso to lift more.|Pulling to the chest instead of the hip.",
        ),
        "Close-Grip Pulldown" to g(
            "Sit under the pads holding a close grip handle.|Pull it to your upper chest, elbows tight to your sides.|Let it rise slowly to straight arms.",
            "Leaning back to heave the weight.|Letting the weight yank your arms up.",
        ),
        "Straight-Arm Pulldown" to g(
            "Stand facing the cable, hinge slightly, arms straight on the bar at head height.|Sweep the bar down to your thighs, keeping the arms straight.|Let it rise back to head height slowly.",
            "Bending the elbows into a pushdown.|Rounding the back.",
        ),
        "Australian Row" to g(
            "Lie under a bar set at hip height and grab it, body straight, heels on the floor.|Pull your chest to the bar, squeezing your shoulder blades.|Lower until your arms are straight.",
            "Letting the hips sag.|Only pulling halfway.",
        ),
        // ── Legs ──
        "Back Squat" to g(
            "Bar on your upper back, feet shoulder width, toes slightly out.|Sit down and back until your thighs are at least level with your knees, chest up.|Drive up through your whole foot to standing.",
            "Knees caving in.|Heels lifting off the floor.",
        ),
        "Leg Press" to g(
            "Sit back with feet shoulder width in the middle of the platform.|Lower until your knees are near your chest, lower back flat on the pad.|Press back up without locking the knees hard.",
            "Lifting your hips off the seat at the bottom.|Using a tiny range of motion.",
        ),
        "Bulgarian Split Squat" to g(
            "Stand a stride in front of a bench and rest the top of your back foot on it.|Lower straight down until your front thigh is about level with the floor.|Drive up through the front heel.",
            "Standing too close to the bench.|Letting the front knee cave inward.",
        ),
        "Front Squat" to g(
            "Rest the bar on the front of your shoulders, elbows high.|Squat down keeping your chest tall and elbows up.|Stand up through your whole foot.",
            "Dropping the elbows so the bar rolls forward.|Rounding the upper back.",
        ),
        "Goblet Squat" to g(
            "Hold a dumbbell or kettlebell at your chest, feet shoulder width.|Squat down between your knees, chest up, elbows inside the knees.|Stand up tall and squeeze your glutes.",
            "Leaning forward and letting the weight pull you down.|Heels lifting.",
        ),
        "Split Squat" to g(
            "Stand in a long stride, back heel up.|Lower your back knee toward the floor, torso upright.|Push back up through the front foot.",
            "A stride so short the front knee shoots forward.|Leaning the torso forward.",
        ),
        "Romanian Deadlift" to g(
            "Stand tall holding the bar at your thighs, knees soft.|Push your hips back and slide the bar down your legs until you feel your hamstrings stretch.|Drive the hips forward to stand tall.",
            "Rounding the back.|Bending the knees into a squat.",
        ),
        "Lying Leg Curl" to g(
            "Lie face down with the pad just above your heels.|Curl your heels toward your glutes.|Lower slowly until your legs are almost straight.",
            "Lifting your hips off the pad.|Dropping the weight on the way down.",
        ),
        "Dumbbell Romanian Deadlift" to g(
            "Stand with a dumbbell in each hand in front of your thighs.|Hinge at the hips, sliding them down your legs with a flat back.|Squeeze your glutes to stand back up.",
            "Rounding the back to reach lower.|Letting the dumbbells drift away from your legs.",
        ),
        "Nordic Curl" to g(
            "Kneel with your heels anchored under a pad or by a partner.|Keep hips straight and lower your body forward as slowly as you can.|Catch yourself with your hands, then pull back up with your hamstrings.",
            "Bending at the hips.|Dropping fast instead of fighting the descent.",
        ),
        "Hip Thrust" to g(
            "Sit with your upper back against a bench and a bar over your hips.|Drive through your heels and lift your hips until your body is flat from shoulders to knees.|Squeeze your glutes at the top, then lower.",
            "Arching the lower back at the top.|Feet too far away so the hamstrings take over.",
        ),
        "Smith Machine Hip Thrust" to g(
            "Set up with your upper back on a bench and the Smith bar across your hips.|Unrack and drive your hips up until your body is flat.|Pause and squeeze, then lower under control.",
            "Overarching the lower back.|Pushing through the toes instead of the heels.",
        ),
        "Glute Bridge" to g(
            "Lie on your back, knees bent, feet flat near your hips.|Push through your heels and lift your hips until your body is straight from shoulders to knees.|Hold a second, then lower.",
            "Arching the back instead of using the glutes.|Rushing the reps.",
        ),
        "Single-Leg Glute Bridge" to g(
            "Lie on your back with one foot planted and the other leg lifted.|Drive through the planted heel to lift your hips level.|Lower slowly and repeat, then switch sides.",
            "Letting the hips tilt to one side.|Pushing through the toes.",
        ),
        // ── Shoulders ──
        "Overhead Press" to g(
            "Hold the bar at your collarbones, grip just outside your shoulders, glutes tight.|Press straight up, moving your head back slightly as the bar passes.|Lock out overhead with the bar over your mid foot.",
            "Leaning far back.|Pressing the bar out in front.",
        ),
        "Dumbbell Lateral Raise" to g(
            "Stand with a dumbbell in each hand at your sides, slight bend in the elbows.|Raise your arms out to the sides until they reach shoulder height.|Lower slowly.",
            "Swinging the body to lift.|Raising above shoulder height and shrugging.",
        ),
        "Seated Dumbbell Shoulder Press" to g(
            "Sit upright with the dumbbells at shoulder height, palms forward.|Press up until your arms are straight overhead.|Lower back to shoulder height.",
            "Arching the back off the pad.|Bringing the dumbbells down only halfway.",
        ),
        "Cable Lateral Raise" to g(
            "Stand side on to a low cable and hold the handle across your body.|Raise your arm out to the side to shoulder height.|Lower slowly, then switch sides.",
            "Leaning away to cheat.|Shrugging the shoulder up.",
        ),
        "Face Pull" to g(
            "Set a rope at head height and hold the ends with thumbs back.|Pull toward your face, elbows high, hands finishing beside your ears.|Return slowly.",
            "Pulling to the chest with elbows low.|Leaning back to move the weight.",
        ),
        "Reverse Pec Deck" to g(
            "Sit facing the pad with the handles at shoulder height.|Sweep your arms back in a wide arc until they are in line with your body.|Return slowly.",
            "Shrugging the shoulders.|Bending the elbows into a row.",
        ),
        "Pike Push-Up" to g(
            "Start in a push-up position and walk your feet in so your hips point up.|Lower the top of your head toward the floor between your hands.|Press back up to straight arms.",
            "Letting the hips drop into a normal push-up.|Flaring the elbows wide.",
        ),
        // ── Arms ──
        "Barbell Curl" to g(
            "Stand tall holding the bar at shoulder width, palms up.|Curl it up, elbows staying at your sides.|Lower it slowly to straight arms.",
            "Swinging the hips to lift.|Elbows drifting forward.",
        ),
        "Incline Dumbbell Curl" to g(
            "Sit back on a bench set at about 45 degrees, arms hanging straight down.|Curl both dumbbells up, keeping the upper arms still.|Lower slowly to a full stretch.",
            "Bringing the elbows forward.|Cutting the stretch at the bottom.",
        ),
        "Cable Curl" to g(
            "Stand facing a low cable with a straight bar, elbows at your sides.|Curl the bar to your shoulders.|Lower it slowly.",
            "Leaning back.|Letting the elbows travel forward.",
        ),
        "Dumbbell Curl" to g(
            "Stand with a dumbbell in each hand, palms forward.|Curl up, turning the wrist slightly out at the top.|Lower slowly to straight arms.",
            "Swinging the dumbbells.|Stopping short at the bottom.",
        ),
        "Preacher Hammer Curl" to g(
            "Rest your upper arm on the preacher pad holding a dumbbell with palm facing in.|Curl it up toward your shoulder.|Lower until your arm is nearly straight.",
            "Lifting the elbow off the pad.|Dropping the weight on the way down.",
        ),
        "Triceps Pushdown" to g(
            "Stand at a high cable, elbows at your sides, hands on the bar or rope.|Push down until your arms are straight.|Let it rise to just above 90 degrees at the elbow.",
            "Elbows flaring and moving.|Leaning over the bar to push with your body.",
        ),
        "Overhead Cable Extension" to g(
            "Face away from the cable with the rope behind your head, elbows by your ears.|Extend your arms forward and up until straight.|Bend slowly back to a deep stretch.",
            "Letting the elbows flare wide.|Arching the lower back.",
        ),
        "EZ Bar Skull Crusher" to g(
            "Lie on a bench holding the EZ bar over your chest.|Bend the elbows to lower the bar just behind your forehead.|Straighten the arms back up.",
            "Letting the elbows drift out.|Moving the upper arms instead of the elbows.",
        ),
        "Parallel-Bar Dip" to g(
            "Support yourself on the bars with straight arms, shoulders down.|Lower until your elbows reach about 90 degrees, leaning slightly forward.|Press back up to straight arms.",
            "Going so deep the shoulders roll forward.|Shrugging up to your ears.",
        ),
        "Bench Dip" to g(
            "Hands on the edge of a bench behind you, legs out in front.|Bend your elbows to lower your hips until your upper arms are level with the floor.|Press back up.",
            "Letting the shoulders roll forward.|Going too deep.",
        ),
        // ── Calves and core ──
        "Standing Calf Raise" to g(
            "Stand with the balls of your feet on a step, heels hanging.|Rise as high as you can onto your toes.|Lower slowly until you feel a stretch in your calves.",
            "Bouncing at the bottom.|Only rising halfway.",
        ),
        "Leg Press Calf Raise" to g(
            "Sit in the leg press with only the balls of your feet on the platform edge.|Push the platform away by pointing your toes.|Let your heels come back to a full stretch.",
            "Bending the knees to help.|Short bouncy reps.",
        ),
        "Single-Leg Calf Raise" to g(
            "Stand on one foot on a step, holding something for balance.|Rise all the way onto your toes.|Lower slowly to a stretch, then switch legs.",
            "Bending the knee.|Rushing the lowering.",
        ),
        "Cable Crunch" to g(
            "Kneel facing a high cable, rope held beside your head.|Curl your ribs toward your hips, rounding the spine.|Return slowly to the start.",
            "Pulling with the arms.|Sitting back onto the heels instead of crunching.",
        ),
        "Hanging Knee Raise" to g(
            "Hang from a bar with straight arms.|Bring your knees up toward your chest, curling the pelvis.|Lower slowly without swinging.",
            "Swinging the body.|Only lifting the legs without curling the hips.",
        ),
        "Dead Bug" to g(
            "Lie on your back, arms up and knees bent over your hips.|Lower one arm and the opposite leg toward the floor, lower back pressed down.|Return and switch sides.",
            "Letting the lower back arch off the floor.|Moving too fast.",
        ),
        "Hanging Leg Raise" to g(
            "Hang from a bar with straight arms and legs together.|Raise your straight legs to hip height or higher.|Lower slowly without swinging.",
            "Using momentum.|Bending the knees to make it easier.",
        ),
        // ── Power ──
        "Snap down" to g(
            "Stand tall and rise onto your toes with arms up.|Drop fast into a quarter squat, swinging the arms back.|Land quiet and balanced and hold for a second.",
            "Landing with stiff legs.|Knees caving in on the landing.",
        ),
        "Pogo hops" to g(
            "Stand tall with ankles stiff and knees almost straight.|Bounce off the balls of your feet with quick small hops.|Keep the contacts short and springy.",
            "Bending the knees deeply.|Landing on the heels.",
        ),
        "Box jump" to g(
            "Stand facing a low box about a foot away, feet hip width.|Swing your arms back, dip into a quarter squat and jump onto the box.|Land softly in a half squat with both feet, stand tall, then step down.",
            "Jumping down instead of stepping down.|Landing with knees caving in.",
        ),
        "Squat jump to balance" to g(
            "Stand with feet hip width.|Dip and jump a little, landing on one leg.|Absorb the landing softly and hold for two seconds.",
            "Landing on a straight leg.|Knee caving on the landing.",
        ),
        "Countermovement jump" to g(
            "Stand tall, feet hip width.|Dip fast into a quarter squat with arms swinging back.|Jump as high as you can and land softly.",
            "Pausing at the bottom.|Landing stiff legged.",
        ),
        "Broad jump" to g(
            "Stand with feet hip width at a line.|Swing the arms back, dip and jump forward as far as you can.|Stick the landing in a half squat.",
            "Falling forward on the landing.|Landing with feet together and knees caving.",
        ),
        "Bounds" to g(
            "Start with a short run up.|Push off one leg and drive the other knee up, flying forward.|Land on the opposite leg and repeat, then walk back.",
            "Short choppy steps.|Landing heavily on the heels.",
        ),
        "Lateral bound" to g(
            "Stand on one leg.|Push off sideways and land on the other leg.|Stick the landing and hold before bounding back.",
            "Knee caving on the landing.|Rushing without sticking each landing.",
        ),
        "Jump squat (light)" to g(
            "Hold light dumbbells at your sides, feet shoulder width.|Squat to a quarter depth and jump straight up fast.|Land softly and reset.",
            "Using weights so heavy you barely leave the floor.|Landing stiff.",
        ),
        "Depth jump" to g(
            "Stand on a box about 30 cm high.|Step off, land on both feet.|Jump straight up the moment you touch down.",
            "Jumping off the box instead of stepping off.|Sinking into a deep squat on landing.",
        ),
        "Single-leg bounds" to g(
            "Stand on one leg.|Hop forward with quick, tall bounds on the same leg.|Walk back and switch legs.",
            "Landing on the heel.|Letting the knee cave in.",
        ),
        "Med-ball chest throw" to g(
            "Stand facing a wall holding a medicine ball at your chest.|Step in and push the ball into the wall as fast as you can.|Catch and reset each rep.",
            "Using a ball so heavy it moves slowly.|Throwing with the arms only.",
        ),
        "Med-ball overhead throw" to g(
            "Hold the ball overhead with feet hip width.|Rise onto your toes, then throw the ball down hard in front of you.|Pick it up and reset.",
            "Rounding the back to pick it up.|Throwing without using the whole body.",
        ),
        "Med-ball rotational throw" to g(
            "Stand side on to a wall holding the ball at your hip.|Rotate your hips first, then throw the ball into the wall.|Catch it and repeat, then switch sides.",
            "Turning with the arms only.|Feet staying flat instead of pivoting.",
        ),
        "Kettlebell swing" to g(
            "Stand with feet shoulder width, kettlebell on the floor in front.|Hike it back between your legs, then snap your hips forward to swing it to chest height.|Let it fall back and hinge to catch it.",
            "Squatting the swing instead of hinging.|Lifting the bell with the arms.",
        ),
        "Push press" to g(
            "Hold the bar at your shoulders.|Dip slightly at the knees, then drive up with the legs.|Use that drive to press the bar overhead to straight arms.",
            "Dipping too deep.|Pressing before the legs finish their drive.",
        ),
        "Clap push-up" to g(
            "Start in a strong push-up position.|Lower, then push up hard so your hands leave the floor and clap.|Land with soft elbows and go straight into the next rep.",
            "Hips sagging on the landing.|Landing with locked elbows.",
        ),
        "Explosive incline push-up" to g(
            "Hands on a bench, body straight.|Lower your chest to the bench.|Push up as fast as you can so your hands leave the bench.",
            "Sagging hips.|Slow, grinding reps.",
        ),
        "Explosive Australian row" to g(
            "Hang under a bar at hip height, body straight.|Pull your chest to the bar as fast as you can.|Lower under control and repeat.",
            "Letting the hips drop.|Losing control on the way down.",
        ),
        "Explosive pull-up" to g(
            "Hang from the bar with straight arms.|Pull as fast as you can, aiming your chest at the bar.|Lower under control to a full hang.",
            "Kicking with the legs.|Dropping fast at the bottom.",
        ),
        "Hang power clean" to g(
            "Stand with the bar at mid thigh, knees soft.|Jump with your hips and shrug as the bar rises close to your body.|Pull under and catch it on your shoulders, elbows high.",
            "Pulling with the arms too early.|Letting the bar swing away from the body.",
        ),
        "Dumbbell high pull" to g(
            "Hold dumbbells in front of your thighs, knees soft.|Drive with your hips and pull the dumbbells up to chest height, elbows high.|Lower and reset.",
            "Using only the arms.|Rounding the back.",
        ),
        "Power punches" to g(
            "Stand in a fighting stance, hands up.|Throw fast, sharp punches, turning the hips with each one.|Snap each punch back to your guard.",
            "Punching with the arm only.|Dropping the guard between punches.",
        ),
        "Squat jump to streamline" to g(
            "Stand with arms overhead, hands stacked.|Squat and jump up tall into a streamline.|Land softly and repeat.",
            "Arms dropping out of streamline.|Landing stiff.",
        ),
        "Pool jump outs" to g(
            "Stand in the pool at the wall with hands on the edge.|Dip, then push and jump up to sit or kneel on the edge.|Lower back in and repeat.",
            "Pulling only with the arms.|Rushing the reps.",
        ),
        "Standing start sprints" to g(
            "Stand in a staggered stance at a line.|Drive hard off the front leg with a strong arm swing.|Sprint 10 to 20 metres, then walk back to recover.",
            "Standing up straight in the first steps.|Short rests between sprints.",
        ),
        "Fast sit-to-stand" to g(
            "Sit on a sturdy chair, feet flat.|Stand up as fast as you can, using the arms for balance only.|Sit back down slowly and repeat.",
            "Using the hands to push up.|Dropping into the chair.",
        ),
        "Fast step-up" to g(
            "Stand facing a low step.|Step up quickly with one foot and drive the other knee up.|Step down slowly and switch legs.",
            "Pushing off the back foot.|Knee caving on the step.",
        ),
        "Explosive wall push-off" to g(
            "Stand an arm's length from a wall.|Lean in to the wall, then push away fast so your hands leave it.|Catch yourself softly and repeat.",
            "Standing too close.|Bending at the hips.",
        ),
    )

    /** The how-to for [name]: its own, or the one for its kind of move. */
    fun forName(name: String): ExerciseHowTo {
        byName[name]?.let { return it }
        byName.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.let { return it.value }
        return byKind(name.lowercase())
    }

    private fun byKind(n: String): ExerciseHowTo = when {
        "plank" in n || "hold" in n || "hang" in n && "raise" !in n -> g(
            "Get into position and brace as if about to be pushed.|Keep your body still and breathe slowly through the hold.|Stop when your form starts to slip.",
            "Holding your breath.|Letting the hips sag or rise.",
        )
        "jump" in n || "hop" in n || "bound" in n -> g(
            "Stand tall, feet hip width.|Dip fast and jump, using your arms.|Land softly with bent knees and reset before the next rep.",
            "Landing with stiff legs.|Knees caving in on the landing.",
        )
        "stretch" in n || "mobility" in n || "yoga" in n -> g(
            "Move slowly into the position until you feel a gentle stretch.|Breathe out and relax a little deeper each breath.|Hold, then ease out slowly.",
            "Bouncing into the stretch.|Pushing into pain.",
        )
        "squat" in n || "lunge" in n || "step" in n -> g(
            "Stand tall with your weight over the middle of your foot.|Bend the knees and hips together, chest up.|Drive back up through your whole foot.",
            "Knees caving in.|Heels lifting.",
        )
        "deadlift" in n || "hinge" in n || "swing" in n || "good morning" in n -> g(
            "Stand tall with knees soft.|Push the hips back with a flat back.|Drive the hips forward to stand.",
            "Rounding the back.|Turning it into a squat.",
        )
        "row" in n || "pull" in n -> g(
            "Start with arms straight and shoulders set.|Pull with your elbows, squeezing your shoulder blades together.|Return slowly to straight arms.",
            "Swinging the body.|Shrugging the shoulders.",
        )
        "press" in n || "push" in n || "dip" in n -> g(
            "Set your shoulders back and down.|Lower under control to a full range.|Press back to straight arms.",
            "Bouncing at the bottom.|Flaring the elbows wide.",
        )
        "curl" in n -> g(
            "Keep your elbows at your sides.|Curl the weight up without swinging.|Lower slowly to straight arms.",
            "Swinging the body.|Elbows drifting forward.",
        )
        "raise" in n || "fly" in n -> g(
            "Start with a soft bend in the elbows.|Lift in a smooth arc, leading with the elbows.|Lower slowly.",
            "Using momentum.|Shrugging the shoulders.",
        )
        "crunch" in n || "sit" in n || "core" in n || "abs" in n -> g(
            "Brace your belly.|Curl your ribs toward your hips slowly.|Return under control without relaxing.",
            "Pulling on your neck.|Rushing the reps.",
        )
        "run" in n || "sprint" in n || "cycl" in n || "swim" in n || "row machine" in n -> g(
            "Start easy for a few minutes to warm up.|Build to the effort the session asks for.|Cool down gently at the end.",
            "Starting too fast.|Skipping the cool down.",
        )
        else -> g(
            "Set up in a stable position and brace.|Move slowly through the full range you control.|Breathe out on the hard part and keep every rep smooth.",
            "Rushing the reps.|Cutting the range short.",
        )
    }
}
