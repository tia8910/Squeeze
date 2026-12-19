package com.squeeze.app.ui.form

import com.squeeze.app.audio.CoachTalk
import com.squeeze.app.ui.scan.CoachLines
import com.squeeze.app.ui.scan.VoiceClips

/**
 * What the coach says when a rep counts: its number straight away, then now and then a few
 * words. A slip gets its form cue; near the target he counts down ("Two more", "Last one");
 * otherwise a short cheer every few reps. On the Quiet coach level only the number and form
 * cues are said.
 *
 * Each call is one line built from recorded clips, the number first, so it plays as one piece:
 * a new rep cuts off whatever is still being said, and the newest number always wins.
 */
internal class RepCaller(private val lines: CoachLines.Picker) {

    /** The words, and the clips that say them, or null clips when one is not recorded. */
    data class Call(val text: String, val ids: List<String>?, val tail: String?)

    private var cheer = 0

    fun call(number: Int, target: Int, issue: String?, rushed: Boolean, talk: CoachTalk): Call {
        val count = numberText(number)
        val tail: Pair<String, String?>? = when {
            issue != null -> cue(issue)
            talk == CoachTalk.QUIET -> null
            number == target -> lines.pick(CoachLines.Moment.FORM_TARGET).let { it to CoachLines.idFor(it) }
            target >= 2 && number == target - 1 -> "Last one." to "form_last_one"
            target >= 3 && number == target - 2 -> "Two more." to "form_two_1"
            rushed -> lines.pick(CoachLines.Moment.FORM_SLOW).let { it to CoachLines.idFor(it) }
            number % CHEER_EVERY == 0 -> CHEERS[cheer++ % CHEERS.size]
            else -> null
        }
        val numberId = VoiceClips.numberId(number)
        val text = if (tail == null) count else "$count ${tail.first}"
        val ids = when {
            numberId == null -> null
            tail == null -> listOf(numberId)
            else -> tail.second?.let { listOf(numberId, it) }
        }
        return Call(text, ids, tail?.first)
    }

    /** A form cue in one of the coach's own phrasings, with its clip when it has one. */
    private fun cue(issue: String): Pair<String, String?> {
        val words = CoachLines.vary(issue)
        val id = VoiceClips.idsFor(words)?.singleOrNull() ?: VoiceClips.idsFor(issue)?.singleOrNull()
        return words to id
    }

    companion object {
        /** A cheer every this many reps, when nothing else is due. */
        const val CHEER_EVERY = 3

        private val CHEERS = listOf(
            "Good rep." to "form_good_rep",
            "Strong." to "form_rep_7",
            "Keep going." to "form_keep_going",
            "Nice one." to "form_rep_2",
            "Solid." to "form_rep_3",
            "That's it." to "form_rep_4",
        )

        private val WORDS = listOf(
            "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine", "Ten",
            "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen", "Seventeen", "Eighteen", "Nineteen", "Twenty",
            "Twenty one", "Twenty two", "Twenty three", "Twenty four", "Twenty five", "Twenty six", "Twenty seven",
            "Twenty eight", "Twenty nine", "Thirty",
        )

        /** "Seven.": the number as the coach says it, digits past thirty. */
        fun numberText(n: Int): String = (WORDS.getOrNull(n - 1) ?: n.toString()) + "."
    }
}
