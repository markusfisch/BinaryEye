package de.markusfisch.android.binaryeye.content

import android.content.Context
import android.provider.Settings
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.actions.ActionRegistry
import de.markusfisch.android.binaryeye.actions.wifi.EasyConnectAction
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private const val CHANNELS = "81/1,115/36"
private const val INFORMATION = "SN=4774LH2b4044"
private const val PUBLIC_KEY =
	"MDkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDIgADURzxmttZoIRIPWGoQMV00XHWCAQIhXruVWOz0NjlkIA="
private const val KEY_ONLY = "DPP:K:$PUBLIC_KEY;;"
private const val CODE =
	"DPP:C:$CHANNELS;I:$INFORMATION;M:5254005828e5;V:2;K:$PUBLIC_KEY;;"

@RunWith(RobolectricTestRunner::class)
class EasyConnectParserTest {
	private val context: Context = RuntimeEnvironment.getApplication()
	private val device = EasyConnectDevice(
		information = INFORMATION,
		macAddress = "52:54:00:58:28:e5",
		channels = CHANNELS,
		version = "2",
		publicKey = PUBLIC_KEY
	)

	@Test
	fun parsesDevice() {
		assertEquals(device, EasyConnectParser.parse(CODE))
		// Robust like the implementation of Android.
		assertEquals(
			device,
			EasyConnectParser.parse(CODE.replace(";V:", ";;X:unknown;V:"))
		)
		assertEquals(
			EasyConnectDevice(null, null, null, null, PUBLIC_KEY),
			EasyConnectParser.parse(KEY_ONLY)
		)
	}

	@Test
	fun rejectsOtherContent() {
		assertNull(EasyConnectParser.parse(""))
		assertNull(EasyConnectParser.parse("DPP: is short for something"))
		assertNull(EasyConnectParser.parse("DPP:I:$INFORMATION;;"))
	}

	@Test
	@Config(sdk = [33])
	fun showsAndConnectsDevice() {
		val bytes = CODE.toByteArray()
		val parsed = parseData(context, CODE, bytes, "QRCode")

		assertEquals(ParsedContentType.EASY_CONNECT, parsed.type)
		assertEquals(
			device.macAddress,
			parsed.valueFor(R.string.easy_connect_mac_address)
		)
		assertEquals(INFORMATION, parsed.getContentPreview(CODE, bytes))
		assertSame(EasyConnectAction, ActionRegistry.getAction(bytes))

		val intent = runBlocking {
			EasyConnectAction.createIntent(context, bytes)
		}
		assertEquals(
			Settings.ACTION_PROCESS_WIFI_EASY_CONNECT_URI,
			intent?.action
		)
		assertEquals(CODE, intent?.dataString)
	}

	@Test
	fun cannotConnectDeviceBeforeAndroid10() {
		assertNull(runBlocking {
			EasyConnectAction.createIntent(context, CODE.toByteArray())
		})
	}
}
