package de.markusfisch.android.binaryeye.content

import android.content.Context
import de.markusfisch.android.binaryeye.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ContentParserTest {
	private val context: Context = RuntimeEnvironment.getApplication()
	private val batch = "LOT-7"
	private val serial = "SERIAL-9"
	private val format = "DataMatrix"
	private val plain = "01095060001343521726123110$batch\u001d21$serial"
	private val hri = "(01)09506000134352(17)261231(10)$batch(21)$serial"

	@Test
	fun parsesGs1RawBytesWithoutChangingDisplayText() {
		val parsed = parseData(context, hri, plain.toByteArray(), format)

		assertEquals(ParsedContentType.GS1_DATA, parsed.type)
		assertEquals(batch, parsed.fields.first { it.key == R.string.gs1_batch }.value)
	}

	@Test
	fun prefersRawBytesOverAmbiguousHumanReadableValues() {
		val ambiguousBatch = "LOT(21)ABC"
		val raw = plain.replace(batch, ambiguousBatch).toByteArray()
		val text = hri.replace(batch, ambiguousBatch)
		val parsed = parseData(context, text, raw, format)

		assertEquals(ParsedContentType.GS1_DATA, parsed.type)
		assertEquals(ambiguousBatch, parsed.fields.first { it.key == R.string.gs1_batch }.value)
		assertEquals(serial, parsed.fields.first { it.key == R.string.gs1_serial }.value)
	}

	@Test
	fun fallsBackToTextWithoutRawBytes() {
		val parsed = parseData(context, hri, ByteArray(0), format)

		assertEquals(ParsedContentType.GS1_DATA, parsed.type)
	}

	@Test
	fun parsesLegacyHumanReadableValuesWithoutRawBytes() {
		val legacyBatch = "LOT(A)"
		val text = hri.replace(batch, legacyBatch)
		val parsed = parseData(context, text, ByteArray(0), format)

		assertEquals(ParsedContentType.GS1_DATA, parsed.type)
		assertEquals(legacyBatch, parsed.fields.first { it.key == R.string.gs1_batch }.value)
	}

	@Test
	fun usesEditedBytesInsteadOfOriginalScanData() {
		val editedBatch = "EDITED"
		val edited = hri.replace(batch, editedBatch)
		val parsed = parseData(context, edited, edited.toByteArray(), format)

		assertEquals(editedBatch, parsed.fields.first { it.key == R.string.gs1_batch }.value)
	}

	@Test
	fun preservesOtherContentParsers() {
		val parsed = parseData(context, "{}", plain.toByteArray(), "QRCode")

		assertEquals(ParsedContentType.JSON, parsed.type)
	}
}
