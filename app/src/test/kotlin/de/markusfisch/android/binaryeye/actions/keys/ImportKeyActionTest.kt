package de.markusfisch.android.binaryeye.actions.keys

import de.markusfisch.android.binaryeye.actions.ActionRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ImportKeyActionTest {
	@Test
	fun recognizesKeys() {
		for (type in listOf(
			"CERTIFICATE",
			"PUBLIC KEY",
			"PRIVATE KEY",
			"EC PRIVATE KEY",
			"ENCRYPTED PRIVATE KEY"
		)) {
			assertEquals(ImportKeyAction, actionFor(pem(type)))
		}
		for (text in listOf(pem("MESSAGE"), "See ${pem("CERTIFICATE")}")) {
			assertNotEquals(ImportKeyAction, actionFor(text))
		}
	}

	private fun pem(type: String) = "-----BEGIN $type-----\nAAAA"

	private fun actionFor(text: String) =
		ActionRegistry.getAction(text.toByteArray())
}
