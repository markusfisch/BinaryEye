package de.markusfisch.android.binaryeye.search

import androidx.annotation.StringRes
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.actions.esim.EsimAction
import de.markusfisch.android.binaryeye.actions.otpauth.OtpExportAction
import de.markusfisch.android.binaryeye.actions.otpauth.OtpauthAction
import de.markusfisch.android.binaryeye.actions.share.isPrescription
import de.markusfisch.android.binaryeye.actions.share.isSmartDevice
import de.markusfisch.android.binaryeye.actions.wifi.EasyConnectAction
import de.markusfisch.android.binaryeye.actions.wifi.WifiAction
import de.markusfisch.android.binaryeye.content.BoardingPassParser
import de.markusfisch.android.binaryeye.content.CzechPaymentParser
import de.markusfisch.android.binaryeye.content.EpcQrParser
import de.markusfisch.android.binaryeye.content.MedicationPlanParser
import de.markusfisch.android.binaryeye.content.SerbianPaymentParser
import de.markusfisch.android.binaryeye.content.SwissQrBillParser
import de.markusfisch.android.binaryeye.content.TwoDDocParser

// What can happen if someone else gets the content.
private val secrets = listOf<Pair<Int, (String) -> Boolean>>(
	R.string.secret_wifi to { !WifiAction.getPassword(it).isNullOrEmpty() },
	R.string.secret_otp to {
		val data = it.toByteArray()
		OtpauthAction.canExecuteOn(data) || OtpExportAction.canExecuteOn(data)
	},
	R.string.secret_prescription to ::isPrescription,
	R.string.secret_device to {
		isSmartDevice(it) || EasyConnectAction.canExecuteOn(it.toByteArray())
	},
	R.string.secret_esim to { EsimAction.canExecuteOn(it.toByteArray()) },
	R.string.secret_personal to { text ->
		listOf<(String) -> Any?>(
			BoardingPassParser::parse,
			MedicationPlanParser::parse,
			EpcQrParser::parse,
			SwissQrBillParser::parse,
			CzechPaymentParser::parse,
			SerbianPaymentParser::parse,
			TwoDDocParser::parse
		).any { it(text) != null }
	}
)

/** Returns why the content should not be passed on, or null. */
@StringRes
fun secretReasonOf(content: String): Int? {
	// Some formats use whitespace as field separators or padding.
	val trimmed = content.trim()
	return secrets.find { (_, matches) ->
		matches(content) || (trimmed != content && matches(trimmed))
	}?.first
}
