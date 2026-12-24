package dev.pi0trdotsys.homebrewweather.update

/**
 * The background check: when to tell the user about a new version, and what to say. No Android classes here, so all of
 * it is tested on the JVM; [UpdateChecker.checkAndNotify] supplies the real phone.
 */
object UpdateWatch {

    enum class Outcome { SWITCHED_OFF, FAILED, UP_TO_DATE, IN_APP, ALREADY_SAID, BLOCKED, SAID }

    interface Phone {
        /** The answer of the check; asks GitHub only when a check is due. */
        fun check(): UpdateChecker.Result

        /** The app is on the screen, where the banner already says it. */
        val inUse: Boolean

        /** Android lets this notification be shown. */
        val allowed: Boolean

        /** Tag of the version the user has already heard of. */
        var said: String?

        /** False when Android did not show the notification. */
        fun say(release: Release): Boolean

        /** Takes the notification away: there is nothing newer any more. */
        fun clear()
    }

    fun run(phone: Phone): Outcome {
        val release = when (val result = phone.check()) {
            is UpdateChecker.Result.Disabled -> return Outcome.SWITCHED_OFF
            is UpdateChecker.Result.Failed -> return Outcome.FAILED
            is UpdateChecker.Result.Current -> {
                phone.clear()
                return Outcome.UP_TO_DATE
            }
            is UpdateChecker.Result.Available -> result.release
        }
        if (phone.inUse) return Outcome.IN_APP
        if (release.tag == phone.said) return Outcome.ALREADY_SAID
        // Remembered only once shown: a version nobody could be told about waits until notifications are allowed.
        if (!phone.allowed || !phone.say(release)) return Outcome.BLOCKED
        phone.said = release.tag
        return Outcome.SAID
    }

    /** From 22:00 to 8:00 the notification comes without a sound. */
    fun quietHour(hour: Int): Boolean = hour >= 22 || hour < 8

    /** [changes] as a list of at most [maxChars] characters; what does not fit is counted by [more], never cut in half. */
    fun summary(changes: List<String>, maxChars: Int, more: (Int) -> String): String {
        val lines = changes.map { "• $it" }
        val all = lines.joinToString("\n")
        if (all.length <= maxChars) return all
        for (shown in lines.size - 1 downTo 1) {
            val text = (lines.take(shown) + more(lines.size - shown)).joinToString("\n")
            if (text.length <= maxChars) return text
        }
        return more(lines.size)
    }
}
