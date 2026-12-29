package de.markusfisch.android.binaryeye

import junit.framework.TestCase.fail

const val BOARDING_PASS =
	"M1DESMARAIS/LUC       EABC123 YULFRAAC 0834 226F001A0025 100"
const val OTP_LINK = "otpauth://totp/me?secret=GEZDGNBV"

fun simpleFail(message: String = "Unknown reason, but failed"): Nothing {
	fail(message)
	throw IllegalStateException("You should never have reached this point in the code, but anyways: $message")
}

inline fun <reified E : Throwable> assertThrows(
	message: String = "Unknown reason, but didn't failed even though should fail",
	block: () -> Unit
) {
	try {
		block()
		fail(message)
	} catch (e: Throwable) {
		if (e !is E) {
			fail("Got unexpected other Throwable: ${e::class.java.simpleName}\n$e")
		}
	}
}
