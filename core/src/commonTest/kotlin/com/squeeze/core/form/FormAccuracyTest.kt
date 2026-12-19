package com.squeeze.core.form

import com.squeeze.core.form.BodySim.Cam
import com.squeeze.core.form.BodySim.Key
import com.squeeze.core.form.BodySim.Limb
import com.squeeze.core.form.BodySim.Pose
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Every exercise in [FormLibrary], done by a simulated person and filmed the way a phone films
 * it, through the same smoother and analyzer the app uses. For each one:
 *
 *  - clean reps all count, with no fault called, from the side the coach asks for, from a
 *    phone a little off that line, from the other side and from further away;
 *  - a third of a rep does not count;
 *  - each fault a coach would see is counted and called out.
 *
 * Every check is listed on standard output, ok or FAIL, to read the coach's accuracy at a glance.
 */
class FormAccuracyTest {

    private val side = Cam(FormView.SIDE, name = "side")
    private val sideOff = Cam(FormView.SIDE, yaw = 30.0, name = "side, 30 off")
    private val sideRight = Cam(FormView.SIDE, rightSide = true, name = "right side")
    private val sideFar = Cam(FormView.SIDE, scale = 0.26, name = "side, far")
    private val floor = Cam(FormView.SIDE, aspect = 4.0 / 3, name = "floor side")
    private val floorOff = Cam(FormView.SIDE, aspect = 4.0 / 3, yaw = 25.0, name = "floor side, 25 off")
    private val floorRight = Cam(FormView.SIDE, aspect = 4.0 / 3, rightSide = true, name = "floor right side")
    private val front = Cam(FormView.FRONT, name = "front")
    private val frontOff = Cam(FormView.FRONT, yaw = 25.0, name = "front, 25 off")
    private val frontFloor = Cam(FormView.FRONT, aspect = 4.0 / 3, name = "front, on its side")

    private val standing = listOf(side, sideOff, sideRight, sideFar)
    private val lying = listOf(floor, floorOff, floorRight)
    private val facing = listOf(front, frontOff)

    /** A fault: the reps go to [work] (and back to [rest], when given) and the coach should say [cue]. */
    private class Fault(
        val name: String,
        val cue: String,
        val work: Pose? = null,
        val rest: Pose? = null,
        val cam: Cam? = null,
        val fast: Boolean = false,
        val keys: List<Key>? = null,
    )

    private class Case(
        val ex: FormExercise,
        val rest: Pose,
        val work: Pose,
        val cams: List<Cam>,
        val faults: List<Fault> = emptyList(),
        val keys: ((Pose, Pose, Int) -> List<Key>)? = null,
        val reps: Int = 5,
        val half: Boolean = true,
    )

    private fun limb(
        hip: Double = 0.0, knee: Double = 0.0, toes: Double = 0.0, thighOut: Double = 5.0, shinOut: Double = 2.0,
        arm: Double = 8.0, elbow: Double = 8.0, plane: Double = 10.0,
    ) = Limb(hip, knee, toes, thighOut, shinOut, arm, elbow, plane)

    private fun pose(pitch: Double = 0.0, l: Limb = Limb(), r: Limb = l, roll: Double = 0.0, legSide: Double = 0.0) =
        Pose(pitch, roll, legSide, l, r)

    private val cases: List<Case> by lazy { buildCases() }

    private fun squat(ex: FormExercise, lean: Double, badLean: Double, arm: Limb.() -> Limb): Case {
        val rest = pose(5.0, limb(hip = 5.0, knee = 5.0).arm())
        val work = pose(lean, limb(hip = 80.0 + lean, knee = 95.0, thighOut = 28.0, shinOut = -5.0).arm())
        return Case(
            ex, rest, work, standing + front,
            faults = listOf(
                Fault("shallow", FormLibrary.CUE_DEEPER, pose(25.0, limb(hip = 70.0, knee = 62.0, thighOut = 18.0).arm())),
                Fault("leaning", ex.rules.first { it.check == Check.TORSO_LEAN }.cue, pose(badLean, limb(hip = 80.0 + badLean, knee = 95.0, thighOut = 28.0, shinOut = -5.0).arm())),
                Fault("knees in", FormLibrary.CUE_KNEES_OUT, pose(lean, limb(hip = 80.0 + lean, knee = 95.0, thighOut = 6.0, shinOut = 12.0).arm()), cam = front),
                Fault("rushed", FormLibrary.CUE_TEMPO, fast = true),
            ),
        )
    }

    private fun buildCases(): List<Case> {
        val list = mutableListOf<Case>()
        val armsForward: Limb.() -> Limb = { copy(arm = 70.0, elbow = 10.0, plane = 0.0) }
        val goblet: Limb.() -> Limb = { copy(arm = 25.0, elbow = 125.0, plane = 0.0) }
        val bar: Limb.() -> Limb = { copy(arm = 45.0, elbow = 120.0, plane = 80.0) }
        list += squat(FormLibrary.SQUAT, 35.0, 62.0, armsForward)
        list += squat(FormLibrary.GOBLET_SQUAT, 28.0, 55.0, goblet)
        list += squat(FormLibrary.BACK_SQUAT, 42.0, 68.0, bar)
        list += squat(FormLibrary.FRONT_SQUAT, 28.0, 55.0, goblet)

        list += Case(
            FormLibrary.LUNGE,
            pose(4.0, limb(hip = 22.0, knee = 12.0), limb(hip = -18.0, knee = 8.0)),
            pose(6.0, limb(hip = 88.0, knee = 92.0), limb(hip = -12.0, knee = 95.0)),
            standing,
            faults = listOf(Fault("leaning", FormLibrary.CUE_CHEST_UP, pose(42.0, limb(hip = 120.0, knee = 92.0), limb(hip = 20.0, knee = 95.0)))),
        )

        val tall = pose(2.0, limb(hip = 2.0, knee = 3.0, arm = 2.0, elbow = 0.0, plane = 0.0))
        list += Case(
            FormLibrary.DEADLIFT, tall,
            pose(68.0, limb(hip = 95.0, knee = 62.0, arm = 68.0, elbow = 0.0, plane = 0.0)),
            standing,
            faults = listOf(
                Fault("no lockout", FormLibrary.CUE_STAND_TALL, rest = pose(14.0, limb(hip = 17.0, knee = 8.0, arm = 14.0, elbow = 0.0, plane = 0.0))),
            ),
        )
        list += Case(
            FormLibrary.ROMANIAN_DEADLIFT, tall,
            pose(72.0, limb(hip = 80.0, knee = 20.0, arm = 72.0, elbow = 0.0, plane = 0.0)),
            standing,
            faults = listOf(
                Fault("squatting it", FormLibrary.CUE_HINGE, pose(55.0, limb(hip = 95.0, knee = 70.0, arm = 55.0, elbow = 0.0, plane = 0.0))),
                Fault("shallow", "Push your hips back a little further.", pose(52.0, limb(hip = 60.0, knee = 18.0, arm = 52.0, elbow = 0.0, plane = 0.0))),
                Fault("no lockout", FormLibrary.CUE_STAND_TALL, rest = pose(14.0, limb(hip = 19.0, knee = 8.0, arm = 14.0, elbow = 0.0, plane = 0.0))),
            ),
        )
        list += Case(
            FormLibrary.HIP_THRUST,
            pose(-60.0, limb(hip = 80.0, knee = 120.0, arm = 0.0)),
            pose(-90.0, limb(hip = 0.0, knee = 90.0, arm = 0.0)),
            lying,
            faults = listOf(Fault("hips low", FormLibrary.CUE_HIPS_UP, pose(-82.0, limb(hip = 17.0, knee = 97.0, arm = 0.0)))),
        )
        list += Case(
            FormLibrary.GLUTE_BRIDGE,
            pose(-90.0, limb(hip = 45.0, knee = 115.0, arm = 0.0)),
            pose(-115.0, limb(hip = 0.0, knee = 105.0, arm = 0.0)),
            lying,
            faults = listOf(Fault("hips low", FormLibrary.CUE_HIPS_UP, pose(-105.0, limb(hip = 14.0, knee = 109.0, arm = 0.0)))),
        )
        list += Case(
            FormLibrary.CALF_RAISE, pose(), pose(l = limb(toes = 26.0)), standing,
            faults = listOf(Fault("half way", "Rise all the way onto your toes.", pose(l = limb(toes = 19.0)))),
        )

        val plankTop = pose(75.0, limb(arm = 75.0, elbow = 0.0, plane = 0.0))
        val plankLow = pose(85.0, limb(arm = -5.0, elbow = 95.0, plane = 0.0))
        list += Case(
            FormLibrary.PUSH_UP, plankTop, plankLow, lying,
            faults = listOf(
                Fault("sagging", FormLibrary.CUE_HIPS_LINE, pose(85.0, limb(hip = -25.0, arm = -5.0, elbow = 95.0, plane = 0.0))),
                Fault("piked", FormLibrary.CUE_HIPS_DOWN, pose(85.0, limb(hip = 32.0, arm = -5.0, elbow = 95.0, plane = 0.0))),
                Fault("shallow", FormLibrary.CUE_LOWER_CHEST, pose(80.0, limb(arm = 30.0, elbow = 66.0, plane = 0.0))),
                Fault("bent arms on top", FormLibrary.CUE_ARMS_STRAIGHT, rest = pose(77.0, limb(arm = 62.0, elbow = 30.0, plane = 0.0))),
            ),
        )
        for (ex in listOf(FormLibrary.BENCH_PRESS, FormLibrary.DUMBBELL_PRESS)) {
            val legs: Limb.() -> Limb = { copy(hip = 60.0, knee = 90.0) }
            list += Case(
                ex,
                pose(-90.0, limb(arm = 90.0, elbow = 3.0, plane = 0.0).legs()),
                pose(-90.0, limb(arm = -10.0, elbow = 100.0, plane = 0.0).legs()),
                lying,
                faults = listOf(
                    Fault("shallow", "Lower the weight to your chest.", pose(-90.0, limb(arm = 20.0, elbow = 72.0, plane = 0.0).legs())),
                    Fault("no lockout", "Press to straight arms.", rest = pose(-90.0, limb(arm = 72.0, elbow = 36.0, plane = 0.0).legs())),
                ),
            )
        }
        list += Case(
            FormLibrary.OVERHEAD_PRESS,
            pose(l = limb(arm = 70.0, elbow = 105.0, plane = 0.0)),
            pose(l = limb(arm = 175.0, elbow = 3.0, plane = 0.0)),
            standing,
            faults = listOf(
                Fault("leaning back", "Squeeze your glutes, no leaning back.", pose(-22.0, limb(arm = 175.0, elbow = 3.0, plane = 0.0))),
                Fault("short", "Press all the way overhead.", pose(l = limb(arm = 150.0, elbow = 30.0, plane = 0.0))),
            ),
        )
        val dipLegs: Limb.() -> Limb = { copy(hip = 20.0, knee = 60.0) }
        list += Case(
            FormLibrary.DIPS,
            pose(10.0, limb(arm = 10.0, elbow = 0.0, plane = 0.0).dipLegs()),
            pose(25.0, limb(arm = -65.0, elbow = 90.0, plane = 0.0).dipLegs()),
            standing,
            faults = listOf(
                Fault("shallow", "Lower until your elbows reach 90 degrees.", pose(18.0, limb(arm = -40.0, elbow = 74.0, plane = 0.0).dipLegs())),
                Fault("no lockout", FormLibrary.CUE_ARMS_STRAIGHT, rest = pose(12.0, limb(arm = -10.0, elbow = 30.0, plane = 0.0).dipLegs())),
            ),
        )
        list += Case(
            FormLibrary.PIKE_PUSH_UP,
            pose(130.0, limb(hip = 95.0, arm = 130.0, elbow = 0.0, plane = 0.0)),
            pose(140.0, limb(hip = 100.0, arm = 60.0, elbow = 90.0, plane = 0.0)),
            lying,
            faults = listOf(
                Fault(
                    "hips low", "Keep your hips high.",
                    pose(118.0, limb(hip = 45.0, arm = 40.0, elbow = 90.0, plane = 0.0)),
                    rest = pose(110.0, limb(hip = 45.0, arm = 110.0, elbow = 0.0, plane = 0.0)),
                ),
            ),
        )

        val hang = limb(hip = 5.0, arm = 172.0, elbow = 3.0, plane = 80.0)
        val pulled = limb(hip = 5.0, arm = 57.0, elbow = 118.0, plane = 80.0)
        for (ex in listOf(FormLibrary.PULL_UP, FormLibrary.CHIN_UP)) {
            val plane = if (ex == FormLibrary.CHIN_UP) 35.0 else 80.0
            val h = hang.copy(plane = plane)
            val p = pulled.copy(plane = plane)
            list += Case(
                ex, pose(l = h), pose(l = p), facing,
                faults = listOf(
                    Fault("chin under", "Pull until your chin clears the bar.", pose(l = p.copy(arm = 86.0, elbow = 89.0))),
                    Fault("uneven", "Pull evenly with both arms.", pose(l = p, r = p.copy(arm = 100.0, elbow = 75.0), roll = 12.0)),
                    Fault("no dead hang", "Hang with straight arms at the bottom.", rest = pose(l = h.copy(arm = 135.0, elbow = 40.0))),
                ),
            )
        }
        for (ex in listOf(FormLibrary.BENT_OVER_ROW, FormLibrary.DUMBBELL_ROW)) {
            val hinge: Limb.() -> Limb = { copy(hip = 75.0, knee = 25.0) }
            list += Case(
                ex,
                pose(60.0, limb(arm = 60.0, elbow = 5.0, plane = 0.0).hinge()),
                pose(60.0, limb(arm = -30.0, elbow = 100.0, plane = 0.0).hinge()),
                standing,
                faults = listOf(Fault("heaving", "Keep your back still, no heaving.", pose(35.0, limb(arm = -55.0, elbow = 100.0, plane = 0.0).hinge()))),
            )
        }

        val down = limb(arm = 3.0, elbow = 15.0, plane = 0.0)
        val up = limb(arm = 8.0, elbow = 140.0, plane = 0.0)
        list += Case(
            FormLibrary.BICEP_CURL, pose(l = down), pose(l = up), facing + side + sideOff,
            faults = listOf(
                Fault("swinging", FormLibrary.CUE_NO_SWING, pose(-18.0, up), cam = side),
                Fault("elbows forward", FormLibrary.CUE_ELBOWS_SIDES, pose(l = up.copy(arm = 50.0, elbow = 95.0)), cam = side),
                Fault("short", FormLibrary.CUE_CURL_UP, pose(l = up.copy(elbow = 110.0))),
            ),
        )
        list += Case(
            // Taking turns, both arms must be seen: from the front.
            FormLibrary.BICEP_CURL, pose(l = down), pose(l = up), facing,
            keys = { rest, _, n -> BodySim.alternate(rest, pose(l = up, r = down), pose(l = down, r = up), n, moveMs = 900) },
            reps = 6, half = false,
        )
        list += Case(
            FormLibrary.TRICEP_EXTENSION,
            pose(8.0, limb(arm = 8.0, elbow = 100.0, plane = 0.0)),
            pose(8.0, limb(arm = 8.0, elbow = 8.0, plane = 0.0)),
            standing,
            faults = listOf(
                Fault("upper arms moving", "Keep your upper arms still.", pose(8.0, limb(arm = 55.0, elbow = 8.0, plane = 0.0))),
                Fault("swinging", FormLibrary.CUE_NO_SWING, pose(28.0, limb(arm = 8.0, elbow = 8.0, plane = 0.0))),
            ),
        )
        val sideArms = limb(arm = 8.0, elbow = 10.0, plane = 90.0)
        val raised = limb(arm = 88.0, elbow = 10.0, plane = 90.0)
        list += Case(
            FormLibrary.LATERAL_RAISE, pose(l = sideArms), pose(l = raised), facing,
            faults = listOf(
                Fault("too high", "Stop at shoulder height.", pose(l = raised.copy(arm = 120.0))),
                Fault("uneven", "Lift both arms evenly.", pose(l = raised, r = raised.copy(arm = 55.0))),
                Fault("short", "Raise your arms to shoulder height.", pose(l = raised.copy(arm = 64.0))),
            ),
        )

        list += Case(
            FormLibrary.SIT_UP,
            pose(-90.0, limb(hip = 45.0, knee = 115.0, arm = 0.0)),
            pose(-25.0, limb(hip = 110.0, knee = 115.0, arm = 0.0)),
            lying,
            faults = listOf(Fault("short", "Sit all the way up.", pose(-48.0, limb(hip = 87.0, knee = 115.0, arm = 0.0)))),
        )
        list += Case(
            FormLibrary.CRUNCH,
            pose(-90.0, limb(hip = 45.0, knee = 115.0, arm = 0.0)),
            pose(-62.0, limb(hip = 73.0, knee = 115.0, arm = 0.0)),
            lying,
        )
        list += Case(
            FormLibrary.LEG_RAISE,
            pose(-90.0, limb(arm = 0.0)),
            pose(-90.0, limb(hip = 92.0, arm = 0.0)),
            lying,
            faults = listOf(
                Fault("short", "Raise your legs a little higher.", pose(-90.0, limb(hip = 72.0, arm = 0.0))),
                Fault("swinging", FormLibrary.CUE_NO_SWING, pose(-68.0, limb(hip = 92.0, arm = 0.0))),
            ),
        )

        val burpeeSquat = pose(40.0, limb(hip = 110.0, knee = 100.0, arm = 40.0, elbow = 0.0, plane = 0.0))
        val burpeeKeys = { plank: Pose -> { rest: Pose, _: Pose, n: Int ->
            buildList {
                add(Key(rest, 1600))
                repeat(n) {
                    add(Key(burpeeSquat, 500)); add(Key(plank, 450)); add(Key(plank, 150))
                    add(Key(burpeeSquat, 450)); add(Key(rest, 500)); add(Key(rest, 400))
                }
            }
        } }
        val fullPlank = pose(82.0, limb(arm = 82.0, elbow = 0.0, plane = 0.0))
        list += Case(
            FormLibrary.BURPEE, pose(l = arm(0.0)), fullPlank,
            listOf(Cam(FormView.SIDE, aspect = 4.0 / 3, scale = 0.3, name = "side, on its side"), Cam(FormView.SIDE, scale = 0.3, name = "side upright")),
            keys = burpeeKeys(fullPlank),
            faults = listOf(
                Fault("no plank", "Kick back into a full plank.", keys = burpeeKeys(pose(68.0, limb(hip = 30.0, arm = 68.0, elbow = 0.0, plane = 0.0)))(pose(l = arm(0.0)), fullPlank, 5)),
            ),
            half = false,
        )
        list += Case(
            FormLibrary.JUMPING_JACKS,
            pose(l = sideArms),
            pose(l = limb(arm = 165.0, elbow = 8.0, plane = 90.0, thighOut = 20.0, shinOut = 18.0)),
            facing,
            keys = { rest, work, n -> BodySim.reps(rest, work, n, downMs = 380, upMs = 380, holdMs = 40, pauseMs = 60) },
            faults = listOf(Fault("arms low", "Bring your arms all the way overhead.", pose(l = limb(arm = 122.0, elbow = 8.0, plane = 90.0, thighOut = 20.0, shinOut = 18.0)))),
        )
        val knee = { h: Double -> limb(hip = h, knee = h) }
        list += Case(
            FormLibrary.HIGH_KNEES, pose(), pose(l = knee(95.0), r = limb()), facing,
            keys = { rest, _, n -> BodySim.alternate(rest, pose(l = knee(95.0), r = limb()), pose(l = limb(), r = knee(95.0)), n, moveMs = 300) },
            reps = 8, half = false,
            faults = listOf(Fault("knees low", "Lift your knees to hip height.", keys = BodySim.alternate(pose(), pose(l = knee(78.0), r = limb()), pose(l = limb(), r = knee(78.0)), 8, moveMs = 300))),
        )
        val climbArm = limb(arm = 75.0, elbow = 0.0, plane = 0.0)
        val drive = { h: Double -> climbArm.copy(hip = h, knee = h + 5) }
        list += Case(
            FormLibrary.MOUNTAIN_CLIMBERS, pose(75.0, climbArm), pose(75.0, drive(100.0), climbArm), lying,
            keys = { rest, _, n -> BodySim.alternate(rest, pose(75.0, drive(100.0), climbArm), pose(75.0, climbArm, drive(100.0)), n, moveMs = 380) },
            reps = 8, half = false,
            faults = listOf(
                Fault(
                    "short", "Drive your knee closer to your chest.",
                    keys = BodySim.alternate(pose(75.0, climbArm), pose(75.0, drive(72.0), climbArm), pose(75.0, climbArm, drive(72.0)), 8, moveMs = 380),
                ),
            ),
        )
        list += Case(
            FormLibrary.KETTLEBELL_SWING, tall,
            pose(70.0, limb(hip = 90.0, knee = 35.0, arm = 60.0, elbow = 0.0, plane = 0.0)),
            standing,
            keys = { rest, work, n -> BodySim.reps(rest, work, n, downMs = 600, upMs = 500, holdMs = 50, pauseMs = 250) },
            faults = listOf(
                Fault("squatting it", FormLibrary.CUE_HINGE, pose(55.0, limb(hip = 100.0, knee = 82.0, arm = 50.0, elbow = 0.0, plane = 0.0))),
                Fault("no snap", "Snap your hips through at the top.", rest = pose(14.0, limb(hip = 17.0, knee = 8.0, arm = 30.0, elbow = 0.0, plane = 0.0))),
            ),
        )
        list += Case(
            FormLibrary.GENERIC,
            pose(l = limb(hip = 90.0, knee = 90.0)),
            pose(l = limb(hip = 90.0, knee = 5.0)),
            listOf(side, sideOff),
            half = false,
        )
        return list
    }

    private fun arm(a: Double) = limb(arm = a)

    private fun keysFor(c: Case, rest: Pose, work: Pose, fast: Boolean = false): List<Key> = when {
        fast -> BodySim.reps(rest, work, c.reps, downMs = 300, upMs = 300, holdMs = 40, pauseMs = 300)
        c.keys != null -> c.keys.invoke(rest, work, c.reps)
        else -> BodySim.reps(rest, work, c.reps)
    }

    /** Reps from the true start position to [work] and back only to [rest]: a rep that does not finish. */
    private fun shortRest(c: Case, rest: Pose, work: Pose) = buildList {
        add(Key(c.rest, 1600))
        repeat(c.reps) {
            add(Key(work, 1000)); add(Key(work, 250)); add(Key(rest, 1000)); add(Key(rest, 400))
        }
        add(Key(c.rest, 1000))
    }

    @Test
    fun `every exercise counts clean reps, ignores part reps and calls its faults`() {
        val failures = mutableListOf<String>()
        val lines = mutableListOf<String>()
        for (c in cases) {
            val start = c.rest
            for (cam in c.cams) {
                for (seed in listOf(3, 11)) {
                    val run = BodySim.play(c.ex, start, keysFor(c, c.rest, c.work), cam, seed)
                    val falseCues = run.results.flatMap { it.issues }.distinct()
                    val ok = run.reps == c.reps && falseCues.isEmpty()
                    lines += "${if (ok) "ok  " else "FAIL"} ${c.ex.id} clean [$cam s$seed]: ${run.reps}/${c.reps} ${if (falseCues.isEmpty()) "" else falseCues}"
                    if (!ok) failures += lines.last()
                }
                if (c.half) {
                    val part = c.rest.lerp(c.work, 0.3)
                    val run = BodySim.play(c.ex, start, BodySim.reps(c.rest, part, 4), cam)
                    val ok = run.reps == 0
                    lines += "${if (ok) "ok  " else "FAIL"} ${c.ex.id} third reps [$cam]: ${run.reps} counted"
                    if (!ok) failures += lines.last()
                }
            }
            for (f in c.faults) {
                val cam = f.cam ?: c.cams.first()
                val keys = f.keys ?: if (f.rest != null) shortRest(c, f.rest, f.work ?: c.work) else keysFor(c, c.rest, f.work ?: c.work, f.fast)
                val run = BodySim.play(c.ex, start, keys, cam)
                // A faulty rep right on the counting line may go uncounted; the fault must be called.
                val called = run.results.count { f.cue in it.issues }
                val ok = run.reps in (c.reps - 1)..c.reps && called >= c.reps - 1
                lines += "${if (ok) "ok  " else "FAIL"} ${c.ex.id} fault ${f.name} [$cam]: ${run.reps}/${c.reps} reps, called on $called ${run.results.map { it.issues }}"
                if (!ok) failures += lines.last()
            }
        }
        println(lines.joinToString("\n"))
        assertTrue(failures.isEmpty(), "${failures.size} of ${lines.size} checks failed:\n" + failures.joinToString("\n"))
    }

    @Test
    fun `holds time the hold and call a slipping position`() {
        val failures = mutableListOf<String>()
        val lines = mutableListOf<String>()
        fun hold(ex: FormExercise, good: Pose, cams: List<Cam>, faults: List<Pair<Pose, String>>, notCalled: List<Pose> = emptyList()) {
            for (cam in cams) {
                val run = BodySim.play(ex, good, listOf(Key(good, 12_000)), cam)
                val issues = run.results.flatMap { it.issues }.distinct()
                val ok = run.seconds >= 11 && issues.isEmpty()
                lines += "${if (ok) "ok  " else "FAIL"} ${ex.id} hold [$cam]: ${run.seconds}s $issues"
                if (!ok) failures += lines.last()
            }
            for ((bad, cue) in faults) {
                val run = BodySim.play(ex, bad, listOf(Key(bad, 12_000)), cams.first())
                val ok = run.results.any { cue in it.issues } && cue in run.cues
                lines += "${if (ok) "ok  " else "FAIL"} ${ex.id} hold fault '$cue': ${run.seconds}s ${run.results.map { it.issues }}"
                if (!ok) failures += lines.last()
            }
            for (bad in notCalled) {
                val run = BodySim.play(ex, bad, listOf(Key(bad, 12_000)), cams.first())
                val ok = run.results.all { it.clean }
                lines += "${if (ok) "ok  " else "FAIL"} ${ex.id} hold, other way: ${run.results.map { it.issues }}"
                if (!ok) failures += lines.last()
            }
        }
        val forearms = limb(arm = 80.0, elbow = 90.0, plane = 0.0)
        hold(
            FormLibrary.PLANK, pose(80.0, forearms), lying,
            listOf(pose(80.0, forearms.copy(hip = -22.0)) to FormLibrary.CUE_HIPS_LINE, pose(80.0, forearms.copy(hip = 28.0)) to FormLibrary.CUE_HIPS_DOWN),
        )
        hold(
            FormLibrary.HANDSTAND, pose(175.0, limb(arm = 178.0, elbow = 0.0, plane = 0.0)), listOf(side, sideOff, sideRight),
            listOf(pose(175.0, limb(hip = -28.0, arm = 178.0, elbow = 0.0, plane = 0.0)) to "Squeeze into one straight line."),
        )
        // Lying on the left side, propped up; the camera in front sees the body as a slope.
        val sidePlank = pose(roll = -72.0)
        val bendA = pose(roll = -72.0, legSide = 18.0)
        val bendB = pose(roll = -72.0, legSide = -18.0)
        val (sagging, lifted) = if (hipBelowLine(bendA)) bendA to bendB else bendB to bendA
        hold(
            FormLibrary.SIDE_PLANK, sidePlank, listOf(frontFloor),
            listOf(sagging to "Lift your hips a little."),
            notCalled = listOf(lifted),
        )
        hold(FormLibrary.GENERIC_HOLD, pose(5.0, limb(hip = 90.0, knee = 90.0)), listOf(side), emptyList())
        println(lines.joinToString("\n"))
        assertTrue(failures.isEmpty(), "${failures.size} of ${lines.size} checks failed:\n" + failures.joinToString("\n"))
    }

    /** Whether the hip sits below the shoulder to ankle line as the front camera sees it (x across, y up). */
    private fun hipBelowLine(p: Pose): Boolean {
        val b = BodySim.body(p)
        val s = b[11]!!
        val h = b[23]!!
        val a = b[27]!!
        val f = (h.x - s.x) / (a.x - s.x)
        return h.y < s.y + (a.y - s.y) * f
    }
}
