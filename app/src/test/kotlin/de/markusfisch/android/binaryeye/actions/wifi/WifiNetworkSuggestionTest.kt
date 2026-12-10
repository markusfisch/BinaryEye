package de.markusfisch.android.binaryeye.actions.wifi

import android.net.wifi.WifiNetworkSuggestion
import android.os.Build
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [Build.VERSION_CODES.VANILLA_ICE_CREAM])
class WifiNetworkSuggestionTest {
	@Test
	fun preservesHiddenNetworkFlag() {
		val hidden = WifiConnector.parse("WIFI:S:example;T:nopass;H:true;;")
			as WifiNetworkSuggestion.Builder
		val visible = WifiConnector.parse("WIFI:S:example;T:nopass;;")
			as WifiNetworkSuggestion.Builder

		assertTrue(hidden.build().isHiddenSsid)
		assertFalse(visible.build().isHiddenSsid)
	}

	@Test
	fun rejectsUnsupportedSecurityTypes() {
		for (type in listOf("WEP", "unknown")) {
			assertNull(WifiConnector.parse("WIFI:S:example;T:$type;P:secret123;;"))
		}
	}

	@Test
	fun rejectsMissingCredentialsForSecuredNetworks() {
		for (type in listOf("WPA", "WPA2", "WPA3", "SAE", "WPA2-EAP", "WPA3-EAP")) {
			assertNull(WifiConnector.parse("WIFI:S:example;T:$type;;"))
			assertNull(WifiConnector.parse("WIFI:S:example;T:$type;P:;;"))
		}
	}

	@Test
	fun acceptsSaeAsWpa3() {
		for (type in listOf("SAE", "WPA3")) {
			val suggestion = WifiConnector.parse("WIFI:S:example;T:$type;P:secret123;;")
				as WifiNetworkSuggestion.Builder
			assertEquals("secret123", suggestion.build().passphrase)
		}
	}
}
