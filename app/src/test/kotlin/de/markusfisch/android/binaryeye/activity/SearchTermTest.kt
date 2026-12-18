package de.markusfisch.android.binaryeye.activity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchTermTest {
	@Test
	fun regularExpressionsMatch() {
		val term = "^ab+c$".toSearchTerm()
		assertTrue("abbc".matchesSearchTerm(term))
		assertFalse("ac".matchesSearchTerm(term))
	}

	@Test
	fun invalidExpressionsAreSearchedAsTheyAre() {
		for (text in listOf("*", "(", "[a", "?")) {
			val term = text.toSearchTerm()
			assertTrue("x${text}y".matchesSearchTerm(term))
			assertFalse("xy".matchesSearchTerm(term))
		}
	}

	@Test
	fun restoredTermsKeepTheirMeaning() {
		val regexText = "^ab+c$"
		val literalText = "("
		for ((text, sample) in listOf(
			regexText to "abbc",
			literalText to "a${literalText}b"
		)) {
			// onSaveInstanceState() keeps the term as a string.
			val saved = text.toSearchTerm().toString()
			assertEquals(text, saved)
			assertTrue(sample.matchesSearchTerm(saved.toSearchTerm()))
		}
	}
}
