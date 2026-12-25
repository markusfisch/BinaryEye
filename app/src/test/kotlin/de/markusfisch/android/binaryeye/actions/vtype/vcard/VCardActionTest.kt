package de.markusfisch.android.binaryeye.actions.vtype.vcard

import android.content.Intent
import android.provider.ContactsContract.Intents.Insert
import de.markusfisch.android.binaryeye.actions.ActionRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class VCardActionTest {
	private val name = "John Doe"
	private val phone = "+493012345678"

	@Test
	fun fillsInContactFromMeCard() {
		val intent = intentFor(
			"MECARD:N:Doe,John;TEL:$phone;TEL:511;" +
					"EMAIL:john@example.com;ORG:ACME;" +
					"ADR:,,1 Main St,Springfield,IL,62701,USA;;"
		)
		assertEquals(name, intent.getStringExtra(Insert.NAME))
		assertEquals(phone, intent.getStringExtra(Insert.PHONE))
		assertEquals("511", intent.getStringExtra(Insert.SECONDARY_PHONE))
		assertEquals("john@example.com", intent.getStringExtra(Insert.EMAIL))
		assertEquals("ACME", intent.getStringExtra(Insert.COMPANY))
		assertEquals(
			"1 Main St\nSpringfield 62701\nIL USA",
			intent.getStringExtra(Insert.POSTAL)
		)
	}

	@Test
	fun unescapesValuesOfMeCard() {
		val intent = intentFor(
			"MECARD:N:Smith\\, Jr.,Ann;ORG:Tom\\; Dick\\: Harry;" +
					"ADR:12 Baker St\\, London;;"
		)
		assertEquals("Ann Smith, Jr.", intent.getStringExtra(Insert.NAME))
		assertEquals("Tom; Dick: Harry", intent.getStringExtra(Insert.COMPANY))
		assertEquals("12 Baker St, London", intent.getStringExtra(Insert.POSTAL))
	}

	@Test
	fun fillsInContactFromMeCardWithSingleName() {
		val intent = intentFor("MECARD:N:$name;TEL:$phone;")
		assertEquals(name, intent.getStringExtra(Insert.NAME))
		assertEquals(phone, intent.getStringExtra(Insert.PHONE))
		assertNull(intent.getStringExtra(Insert.EMAIL))
	}

	@Test
	fun fillsInContactFromVCard() {
		val intent = intentFor(
			"BEGIN:VCARD\r\nVERSION:3.0\r\nFN:$name\r\nTEL:$phone\r\nEND:VCARD\r\n"
		)
		assertEquals(name, intent.getStringExtra(Insert.NAME))
		assertEquals(phone, intent.getStringExtra(Insert.PHONE))
	}

	private fun intentFor(content: String): Intent {
		val data = content.toByteArray()
		assertSame(VCardAction, ActionRegistry.getAction(data))
		return runBlocking {
			VCardAction.createIntent(RuntimeEnvironment.getApplication(), data)
		}
	}
}
