package de.markusfisch.android.binaryeye.actions.wifi

import android.net.wifi.WifiNetworkSuggestion
import android.os.Build
import org.junit.Assert.assertFalse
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
}
