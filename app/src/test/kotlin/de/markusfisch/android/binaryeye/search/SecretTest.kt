package de.markusfisch.android.binaryeye.search

import de.markusfisch.android.binaryeye.BOARDING_PASS
import de.markusfisch.android.binaryeye.OTP_LINK
import de.markusfisch.android.binaryeye.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val OTP_EXPORT = "otpauth-migration://offline?data=CjEK"

@RunWith(RobolectricTestRunner::class)
class SecretTest {
	@Test
	fun recognizesSecrets() {
		listOf(
			"WIFI:S:Guests;T:WPA;P:secret;;" to R.string.secret_wifi,
			"WIFI:S:Guests;T:nopass;;" to null,
			OTP_LINK to R.string.secret_otp,
			OTP_EXPORT to R.string.secret_otp,
			" $OTP_EXPORT " to R.string.secret_otp,
			BOARDING_PASS to R.string.secret_personal,
			"""{"urls":["Task/160.0/${'$'}accept?ac=77"]}""" to
					R.string.secret_prescription,
			"MT:Y.K9042C00KA0648G00" to R.string.secret_device,
			"X-HM://0023ISYWYABCD" to R.string.secret_device,
			"LPA:1${'$'}smdp.example.com${'$'}04386-AGYFT" to
					R.string.secret_esim,
			"""<MP v="028"><P g="Michaela" f="Musterhausen"/></MP>""" to
					R.string.secret_personal,
			"https://example.com/" to null,
			"4006381333931" to null,
			"Some text" to null
		).forEach { (content, reason) ->
			assertEquals(content, reason, secretReasonOf(content))
		}
	}
}
