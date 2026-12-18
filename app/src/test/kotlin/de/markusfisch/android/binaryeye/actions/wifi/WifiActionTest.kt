package de.markusfisch.android.binaryeye.actions.wifi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WifiActionTest {
	private fun wifi(ssid: String, password: String) = "WIFI:S:$ssid;T:WPA;P:$password;;"

	@Test
	fun passwordIsTakenFromTheGivenContent() {
		val password = "secret"
		val content = wifi("home", password)
		// Checking another code must not change the password.
		val other = "other"
		WifiAction.canExecuteOn(wifi(other, other).toByteArray())
		assertEquals(password, WifiAction.getPassword(content))
	}

	@Test
	fun noPasswordForOtherContent() {
		assertNull(WifiAction.getPassword("https://example.com/"))
	}
}
