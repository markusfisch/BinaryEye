package de.markusfisch.android.binaryeye.content

import android.util.Base64
import de.markusfisch.android.binaryeye.widget.toHexDigits
import java.math.BigDecimal
import java.security.MessageDigest
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

const val RECEIPT_CURRENCY = "EUR"

data class GermanReceipt(
	val type: String,
	val turnovers: ReceiptTurnovers?,
	val payments: List<ReceiptPayment>,
	val start: ReceiptTime,
	val end: ReceiptTime,
	val registerSerial: String,
	val securityModuleSerial: String?,
	val transactionNumber: String,
	val signatureCounter: String
)

/** Gross amounts by tax rate. There are no percentages in the code, and
 * those have changed over time. */
data class ReceiptTurnovers(
	val standard: BigDecimal,
	val reduced: BigDecimal,
	// There are two average rates for agriculture and forestry.
	val average: List<BigDecimal>,
	val untaxed: BigDecimal
) {
	val total: BigDecimal
		get() = standard + reduced + average.reduce(BigDecimal::add) + untaxed
}

data class ReceiptPayment(
	val amount: BigDecimal,
	val cash: Boolean,
	val currency: String
)

/** The date is null if the text has an unknown format. */
data class ReceiptTime(val text: String, val date: Date?)

/** Parses the QR code on German receipts, as in annex I of the DSFinV-K
 * by the Federal Central Tax Office. The signature isn't verified. */
object GermanReceiptParser {
	private const val PREFIX = "V0;"
	private const val SEPARATOR = ";"

	// The data of the process may contain separators, so what's behind
	// it needs to be counted from the end.
	private const val FIELDS_BEFORE_DATA = 3
	private const val FIELDS_AFTER_DATA = 8

	private const val CASH = "Bar"
	private const val CASHLESS = "Unbar"
	private const val TAX_RATES = 5

	private val numberRegex = Regex("[0-9]+")
	private val amountRegex = Regex("-?[0-9]+(\\.[0-9]+)?")
	private val currencyRegex = Regex("[A-Z]{3}")
	private val timeRegex =
		Regex("([0-9]{4}(-[0-9]{2}){2}T[0-9]{2}(:[0-9]{2}){2})(\\.[0-9]+)?Z")
	private val versionRegex = Regex("-V[0-9]+$")

	fun parse(s: String): GermanReceipt? {
		if (!s.startsWith(PREFIX)) {
			return null
		}
		val fields = s.trim().split(SEPARATOR)
		if (fields.size <= FIELDS_BEFORE_DATA + FIELDS_AFTER_DATA) {
			return null
		}
		val (_, registerSerial, processType) = fields
		val processData = fields
			.drop(FIELDS_BEFORE_DATA)
			.dropLast(FIELDS_AFTER_DATA)
			.joinToString(SEPARATOR)
			.split('^')
		val (transactionNumber, signatureCounter, start, end) =
			fields.takeLast(FIELDS_AFTER_DATA)
		if (processType.isEmpty() ||
			!transactionNumber.matches(numberRegex) ||
			!signatureCounter.matches(numberRegex)
		) {
			return null
		}
		// Turnovers and payments are always last. What's in front of them
		// is the type in version 1 and the number of the receipt and the
		// table in version 2, where the type is the one of the process.
		val turnovers = processData.takeIf { it.size > 2 }
			?.let { parseTurnovers(it[it.size - 2]) }
		return GermanReceipt(
			type = processData.first().takeIf {
				turnovers != null && processType.endsWith("-V1")
			} ?: processType.replace(versionRegex, ""),
			turnovers = turnovers,
			payments = if (turnovers != null) {
				processData.last().split('_').mapNotNull(::parsePayment)
			} else {
				emptyList()
			},
			start = parseTime(start),
			end = parseTime(end),
			registerSerial = registerSerial,
			securityModuleSerial = serialOf(fields.last()),
			transactionNumber = transactionNumber,
			signatureCounter = signatureCounter
		)
	}

	private fun parseTurnovers(s: String): ReceiptTurnovers? {
		val amounts = s.split('_').mapNotNull(::parseAmount)
		if (amounts.size != TAX_RATES) {
			return null
		}
		return ReceiptTurnovers(
			standard = amounts[0],
			reduced = amounts[1],
			average = amounts.subList(2, 4),
			untaxed = amounts[4]
		)
	}

	private fun parsePayment(s: String): ReceiptPayment? {
		val parts = s.split(':')
		val currency = parts.getOrElse(2) { RECEIPT_CURRENCY }
		val method = parts.getOrNull(1)
		if (method != CASH && method != CASHLESS ||
			!currency.matches(currencyRegex)
		) {
			return null
		}
		return ReceiptPayment(
			parseAmount(parts.first()) ?: return null,
			method == CASH,
			currency
		)
	}

	private fun parseAmount(s: String): BigDecimal? =
		if (s.matches(amountRegex)) BigDecimal(s) else null

	private fun parseTime(s: String) = ReceiptTime(
		s,
		timeRegex.matchEntire(s)?.let { match ->
			try {
				SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
					timeZone = TimeZone.getTimeZone("UTC")
					isLenient = false
				}.parse(match.groupValues[1])
			} catch (_: ParseException) {
				null
			}
		}
	)

	// The serial number of the security module isn't in the code, but it's
	// defined to be the hash of its public key.
	private fun serialOf(publicKey: String): String? = try {
		Base64.decode(publicKey, Base64.DEFAULT)
			.takeIf { it.isNotEmpty() }
			?.let {
				MessageDigest.getInstance("SHA-256")
					.digest(it)
					.toHexDigits()
					.lowercase(Locale.US)
			}
	} catch (_: IllegalArgumentException) {
		null
	}
}
