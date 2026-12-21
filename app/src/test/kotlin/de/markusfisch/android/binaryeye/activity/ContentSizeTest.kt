package de.markusfisch.android.binaryeye.activity

import android.content.res.Resources
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ContentSizeTest {
	private val resources: Resources = RuntimeEnvironment.getApplication().resources
	private val hello = "Hello"
	private val helloSize = "5 characters"

	private fun assertSize(expected: String, text: String, bytes: ByteArray) =
		assertEquals(
			expected,
			resources.contentSize(text, bytes, binary = false, modified = false)
		)

	@Test
	fun countsCharactersOfText() {
		assertSize(helloSize, hello, hello.toByteArray())
	}

	@Test
	fun addsBytesIfTheyDiffer() {
		assertSize(
			"$helloSize, 7 bytes",
			hello,
			hello.toByteArray() + ByteArray(2)
		)
		val umlaut = "ä"
		assertSize("1 character, 2 bytes", umlaut, umlaut.toByteArray())
		// One character, even if it takes two chars in a String.
		val emoji = "\uD83D\uDE00"
		assertSize("1 character, 4 bytes", emoji, emoji.toByteArray())
	}

	@Test
	fun countsBytesOfBinaryContent() {
		assertEquals(
			"5 bytes",
			resources.contentSize(
				"",
				byteArrayOf(0, -1, 16, -85, -128),
				binary = true,
				modified = false
			)
		)
	}

	@Test
	fun tellsIfTheContentWasModified() {
		assertEquals(
			"$helloSize (modified)",
			resources.contentSize(
				hello,
				hello.toByteArray(),
				binary = false,
				modified = true
			)
		)
	}
}
