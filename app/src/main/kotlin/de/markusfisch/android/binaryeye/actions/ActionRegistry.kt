package de.markusfisch.android.binaryeye.actions

import de.markusfisch.android.binaryeye.actions.esim.EsimAction
import de.markusfisch.android.binaryeye.actions.fido.FidoAction
import de.markusfisch.android.binaryeye.actions.geo.GeoAction
import de.markusfisch.android.binaryeye.actions.keys.ImportKeyAction
import de.markusfisch.android.binaryeye.actions.mail.MailAction
import de.markusfisch.android.binaryeye.actions.mail.MatMsgAction
import de.markusfisch.android.binaryeye.actions.otpauth.OtpExportAction
import de.markusfisch.android.binaryeye.actions.otpauth.OtpauthAction
import de.markusfisch.android.binaryeye.actions.payment.PaymentAction
import de.markusfisch.android.binaryeye.actions.product.ProductAction
import de.markusfisch.android.binaryeye.actions.search.OpenOrSearchAction
import de.markusfisch.android.binaryeye.actions.share.ShareAction
import de.markusfisch.android.binaryeye.actions.sms.SmsAction
import de.markusfisch.android.binaryeye.actions.tel.TelAction
import de.markusfisch.android.binaryeye.actions.vtype.vcard.VCardAction
import de.markusfisch.android.binaryeye.actions.vtype.vevent.VEventAction
import de.markusfisch.android.binaryeye.actions.web.WebAction
import de.markusfisch.android.binaryeye.actions.wifi.EasyConnectAction
import de.markusfisch.android.binaryeye.actions.wifi.WifiAction

object ActionRegistry {
	val DEFAULT_ACTION: Action = OpenOrSearchAction

	private val REGISTRY: Set<Action> = setOf(
		MailAction,
		MatMsgAction,
		EasyConnectAction,
		EsimAction,
		FidoAction,
		GeoAction,
		ImportKeyAction,
		OtpauthAction,
		OtpExportAction,
		PaymentAction,
		ProductAction,
		ShareAction,
		SmsAction,
		TelAction,
		VCardAction,
		VEventAction,
		WifiAction,
		// Try WebAction last because recognizing colloquial URLs is
		// very aggressive.
		WebAction
	)

	fun getAction(data: ByteArray, format: String? = null): Action = REGISTRY.find {
		it.canExecuteOn(data, format)
	} ?: DEFAULT_ACTION
}
