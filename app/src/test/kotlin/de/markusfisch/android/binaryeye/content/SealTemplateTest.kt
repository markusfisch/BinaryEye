package de.markusfisch.android.binaryeye.content

import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.keys.EcKeyPair
import de.markusfisch.android.binaryeye.keys.KeyEntry
import de.markusfisch.android.binaryeye.keys.curveNames
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Calendar
import de.tsenger.vdstools.generic.SealParser as VdsSealParser

@RunWith(RobolectricTestRunner::class)
class SealTemplateTest {
	private val values = mapOf(
		SealInput.DOCUMENT_NUMBER to "T2000AK47",
		SealInput.DOCUMENT_REFERENCE to "A1234567",
		SealInput.EXPIRY_DATE to "2031-12-24",
		SealInput.AGS to "05314000",
		SealInput.ADDRESS to "53175HOLBEINSTRASSE 9",
		SealInput.POSTAL_CODE to "53175",
		SealInput.SOCIAL_INSURANCE_NUMBER to "65170839J003",
		SealInput.SURNAME to "Müller",
		SealInput.FIRST_NAME to "Änne",
		SealInput.BIRTH_NAME to "Weiß"
	)
	private val today = Calendar.getInstance().run {
		LocalDate(
			get(Calendar.YEAR),
			get(Calendar.MONTH) + 1,
			get(Calendar.DAY_OF_MONTH)
		)
	}

	@Test
	fun createsVerifiableSeals() {
		for (curveName in curveNames) {
			val keyPair = EcKeyPair.generate(curveName)
			val certificate = keyPair.createCertificate("DE", "XY", 5)
			for (template in SealTemplate.entries) {
				val name = "$curveName $template"
				val status = verify(
					template.build(values, keyPair, certificate, today),
					template,
					KeyEntry(name, keyPair.publicKey, certificate)
				)
				assertEquals(
					name,
					SealVerification.VERIFIED_BY_ADDED_KEY,
					status.verification
				)
				assertEquals(name, status.keyName)
			}
		}
	}

	@Test
	fun embedsCertificate() {
		val keyPair = EcKeyPair.generate(curveNames.first())
		val certificate = keyPair.createCertificate("AT", "01", 5)
		val status = verify(
			SealTemplate.IDB.build(values, keyPair, certificate, today, true),
			SealTemplate.IDB
		)
		assertEquals(SealVerification.ISSUER_UNKNOWN, status.verification)
		assertEquals(certificate, status.signer)
	}

	private fun verify(
		content: Any,
		template: SealTemplate,
		vararg added: KeyEntry
	): SealStatus {
		val seal = VdsSealParser().parse(
			if (content is ByteArray) {
				content.toString(Charsets.ISO_8859_1)
			} else {
				content as String
			}
		)
		for (input in template.inputs) {
			assertEquals(
				values[input],
				seal.messageList.first { it.name == input.name }.value.toString()
			)
		}
		return SealVerifier.verify(
			seal,
			SealCertificates(emptyList(), added.toList()) { emptyList() }
		)
	}

	@Test
	fun checksInputs() {
		for ((input, value) in values) {
			assertNull(input.name, input.check(input.normalize(value)))
			assertEquals(
				if (input.isRequired) R.string.error_required_field else null,
				input.check("")
			)
		}
		val input = SealInput.DOCUMENT_NUMBER
		assertEquals("ABC1234", input.normalize(" abc1234 "))
		assertEquals(R.string.seal_invalid_characters, input.check("ABC-1234"))
		assertEquals(R.string.seal_invalid_length, input.check("ABC"))
		assertTrue("Müller" == SealInput.SURNAME.normalize("Müller"))
	}
}
