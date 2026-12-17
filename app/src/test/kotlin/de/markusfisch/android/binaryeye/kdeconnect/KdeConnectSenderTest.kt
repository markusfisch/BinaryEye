package de.markusfisch.android.binaryeye.kdeconnect

import android.content.Intent
import junit.framework.TestCase.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class KdeConnectSenderTest {
	@Test
	fun createKdeConnectIntent() {
		val text = "test scan"
		val intent = createKdeConnectIntent(text)

		assertEquals(Intent.ACTION_SEND, intent.action)
		assertEquals("text/x-keystrokes", intent.type)
		assertEquals("org.kde.kdeconnect_tp", intent.component?.packageName)
		assertEquals(
			"org.kde.kdeconnect.plugins.mousepad.SendKeystrokesToHostActivity",
			intent.component?.className
		)
		assertEquals(text, intent.getStringExtra(Intent.EXTRA_TEXT))
	}
}
