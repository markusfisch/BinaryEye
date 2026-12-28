package de.markusfisch.android.binaryeye.actions.share

import de.markusfisch.android.binaryeye.actions.ActionRegistry
import de.markusfisch.android.binaryeye.content.PIX
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ShareActionTest {
	@Test
	fun sharesPaymentCodes() {
		for (text in listOf(
			"BCD\n002\n1\nSCT\n\nJane Doe\nDE33100205000001194700",
			"SPC\n0200\n1\nCH4431999123000889012\nS\nMax Muster" +
					"\nMusterstrasse\n123\n8000\nSeldwyla\nCH" +
					"${"\n".repeat(8)}1.00\nCHF${"\n".repeat(8)}NON\n\n\nEPD",
			PIX,
			"SPD*1.0*ACC:CZ9106000000000000000123*AM:450.00",
			"K:PR|V:01|C:1|R:840000000095584510|N:Čigra|I:RSD1025,1"
		)) {
			assertSame(text, ShareAction, actionFor(text))
		}
	}

	@Test
	fun ignoresOtherContent() {
		for (text in listOf("", "BCD", "SPC", "SPD*1.0*", "K:PR|")) {
			assertNotSame(text, ShareAction, actionFor(text))
		}
	}

	private fun actionFor(text: String) =
		ActionRegistry.getAction(text.toByteArray())
}
