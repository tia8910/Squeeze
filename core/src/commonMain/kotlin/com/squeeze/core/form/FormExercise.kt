package com.squeeze.core.form

/** Where the phone should see the body from. */
enum class FormView { SIDE, FRONT }

/** Reps are counted; holds are timed in seconds. */
enum class FormMode { REPS, HOLD }

/** The areas the picker groups exercises by. */
enum class FormGroup(val label: String) {
    LEGS("Legs"),
    PUSH("Push"),
    PULL("Pull"),
    ARMS("Arms"),
    CORE("Core"),
    FULL_BODY("Full body"),
}

/**
 * The one number per frame that a rep swings through. Joint angles are in degrees, read in
 * the picture plane, on one side of the body.
 */
enum class Signal {
    /** Hip, knee, ankle. */
    KNEE,

    /**
     * Knee bend that reads from either view: the smaller of the knee angle and an estimate from
     * how far the hip has dropped toward knee height, so a squat facing the camera still counts.
     */
    KNEE_DEPTH,

    /** Shoulder, hip, knee. */
    HIP,

    /** Hip flexion estimated from knee height against the hip, readable from the front. */
    HIP_LIFT,

    /** Shoulder, elbow, wrist. */
    ELBOW,

    /** Hip, shoulder, elbow: how far the upper arm is raised from the side of the body. */
    SHOULDER,

    /** Knee, ankle, toe. */
    ANKLE,

    /** The hip to shoulder line against straight up: 0 standing, 90 lying flat, 180 upside down. */
    TILT,
}

/** Which side of the body feeds the count. */
enum class SidePick {
    /** The side the camera sees best, kept unless the other gets much clearer. */
    BEST,

    /** Whichever visible side has moved further into the rep: alternating arms or a split stance. */
    MOST,
}

/** The form checks a rule can make. Limits are in degrees unless noted. */
enum class Check {
    /** The rep reached at least [FormRule.limit] at its working end (range of motion). */
    DEPTH,

    /** The rep came back to at least [FormRule.limit] at the rest end (lockout). */
    LOCKOUT,

    /** The rep went past [FormRule.limit] at the working end, too far. */
    OVERSHOOT,

    /** The torso leaned more than the limit from upright. */
    TORSO_LEAN,

    /** The torso moved more than the limit from where the rep started: swinging, momentum. */
    SWING,

    /** Shoulder, hip, ankle line bent below the limit with the hip low. */
    HIP_SAG,

    /** The same line bent below the limit with the hip high. */
    HIP_PIKE,

    /** The same line bent below the limit either way. */
    BODY_LINE,

    /** Facing the camera, knee width fell below the limit times ankle width. */
    KNEE_VALGUS,

    /** Hip, shoulder, elbow angle at the bottom of a press went above the limit. */
    ELBOW_FLARE,

    /** The elbow wandered more than the limit, as a fraction of torso length, from under the shoulder. */
    ELBOW_DRIFT,

    /** The hip angle opened past the limit: hips dropped on a pike. */
    HIPS_LOW,

    /** The knee bent below the limit: squatting a hinge. */
    KNEE_BEND,

    /** The nose stayed below the wrists by more than the limit (fraction of the frame). */
    CHIN_OVER_BAR,

    /**
     * Facing the camera, the sides differed by more than the limit: for raises the hands' heights
     * as a share of torso length, otherwise the shoulder line's tip from level in degrees.
     */
    SYMMETRY,

    /** The rep took less than the limit, in milliseconds. */
    TEMPO,
}

/** One form rule: what to check, where the line is and what the coach says when it is crossed. */
data class FormRule(val check: Check, val limit: Double, val cue: String)

/**
 * One exercise the form coach knows, as data.
 *
 * A rep starts when [signal] leaves [rest] toward [count], counts once it reaches [count] and
 * closes when it comes back past [rest]. A hold times every second the signal stays inside
 * [holdMin] to [holdMax]. A null [signal] counts the joint that moves most.
 *
 * @param logName the name sets are saved under when the plan has none of its own
 * @param muscleGroup the training group name sets are logged to, or empty
 * @param alternating each side is counted on its own: one rep per knee drive
 * @param weighted the set asks for the weight used
 * @param reachFallback when the elbows are hidden, the shoulder to wrist distance stands in for
 *   the elbow angle (presses and push ups seen from the front or from above)
 */
class FormExercise(
    val id: String,
    val label: String,
    val logName: String,
    val group: FormGroup,
    val muscleGroup: String,
    val view: FormView,
    val signal: Signal?,
    val rest: Double = 0.0,
    val count: Double = 0.0,
    val rules: List<FormRule> = emptyList(),
    val mode: FormMode = FormMode.REPS,
    val holdMin: Double = 0.0,
    val holdMax: Double = 180.0,
    val pick: SidePick = SidePick.BEST,
    val alternating: Boolean = false,
    val weighted: Boolean = false,
    val reachFallback: Boolean = false,
) {
    val sideOn: Boolean get() = view == FormView.SIDE
    val isHold: Boolean get() = mode == FormMode.HOLD
    val isGeneric: Boolean get() = signal == null

    /** The quickest a rep may take before the coach asks for control, or 0 when speed is the point. */
    val tempoMs: Long get() = rules.firstOrNull { it.check == Check.TEMPO }?.limit?.toLong() ?: 0L

    override fun equals(other: Any?) = other is FormExercise && other.id == id
    override fun hashCode() = id.hashCode()
    override fun toString() = id
}
