package de.markusfisch.android.binaryeye.text

import java.util.regex.PatternSyntaxException

// Returns null if the pattern isn't a valid regular expression.
fun String.toRegexOrNull(): Regex? = try {
	toRegex()
} catch (_: PatternSyntaxException) {
	null
}
