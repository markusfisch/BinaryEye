package de.markusfisch.android.binaryeye.activity

import android.app.Activity
import android.os.Looper
import android.view.View
import android.widget.TextView
import androidx.core.view.isVisible
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.app.prefs
import de.markusfisch.android.binaryeye.database.Scan
import de.markusfisch.android.binaryeye.keys.EcKeyPair
import de.markusfisch.android.binaryeye.keys.MasterLists
import de.markusfisch.android.binaryeye.keys.bouncyCastle
import de.markusfisch.android.binaryeye.keys.idbReference
import de.markusfisch.android.zxingcpp.ZxingCpp.BarcodeFormat
import de.tsenger.vdstools.EcdsaSigner
import de.tsenger.vdstools.idb.IdbSeal
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.X509CertificateHolder
import org.bouncycastle.cert.X509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowDialog
import java.io.IOException
import java.math.BigInteger
import java.security.KeyFactory
import java.security.spec.PKCS8EncodedKeySpec
import java.time.Instant
import java.util.Date
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
class MasterListDownloadTest {
	private val context = RuntimeEnvironment.getApplication()
	private val lists = MasterLists(context)
	private val originalDownload = MasterLists.download
	private val showRecreation = prefs.showRecreation
	private val downloads = AtomicInteger()
	// Downloads wait until the loading state was checked.
	private val loadingChecked = CountDownLatch(1)
	private val keyPair = EcKeyPair.generate(CURVE)

	@Volatile
	private var isOffline = false

	@Before
	fun prepare() {
		// The native library isn't available.
		prefs.showRecreation = false
		val list = checkNotNull(
			javaClass.getResourceAsStream("/vds/DE_ML_2026-12-03-10-19-33.ml")
		).use { it.readBytes() }
		MasterLists.download = {
			downloads.incrementAndGet()
			loadingChecked.await(10, TimeUnit.SECONDS)
			if (isOffline) throw IOException() else list
		}
	}

	@After
	fun restore() {
		prefs.showRecreation = showRecreation
		MasterLists.download = originalDownload
		// Everything is cached for the whole process.
		lists.remove("nothing")
	}

	private fun certify(issuer: String) = X509CertificateHolder(
		X509v3CertificateBuilder(
			X500Name(issuer),
			BigInteger.ONE,
			Date.from(Instant.parse("${DATE}T00:00:00Z")),
			Date.from(Instant.parse("${DATE}T23:59:59Z")),
			X500Name(SIGNER),
			keyPair.publicKey
		).build(
			JcaContentSignerBuilder("SHA256withECDSA")
				.setProvider(bouncyCastle)
				.build(
					KeyFactory.getInstance("EC", bouncyCastle).generatePrivate(
						PKCS8EncodedKeySpec(keyPair.privateKey.encoded)
					)
				)
		).encoded
	)

	private fun sealOf(signer: X509CertificateHolder) = Scan(
		IdbSeal.Builder()
			.countryIdentifier("UTO")
			.certificateReference(signer.idbReference().hexToByteArray())
			.signingDate(DATE)
			.signerCertificate(signer.encoded)
			.addMessage("DOCUMENT_NUMBER", "M2027")
			.build(EcdsaSigner(keyPair.privateKey.encoded, CURVE))
			.rawString,
		null,
		BarcodeFormat.DataMatrix
	)

	private inline fun <reified T : Activity> launch(
		scan: Scan,
		block: (T) -> Unit
	) = Robolectric.buildActivity(
		T::class.java,
		DecodeActivity.newIntent(context, scan)
	).setup().use { block(it.get()) }

	private fun waitFor(condition: () -> Boolean) {
		repeat(200) {
			shadowOf(Looper.getMainLooper()).idle()
			if (condition()) {
				return
			}
			Thread.sleep(20)
		}
		throw AssertionError("timeout")
	}

	// Enough for a download to start.
	private fun settle() = repeat(5) {
		shadowOf(Looper.getMainLooper()).idle()
		Thread.sleep(20)
	}

	private fun View.summary() =
		findViewById<TextView>(R.id.seal_summary).text.toString()

	private fun View.shows(id: Int) = findViewById<View>(id).isVisible

	private fun checkDownload(card: () -> View) {
		val failed = context.getString(R.string.master_list_failed)
		val unknown = context.getString(
			R.string.idb_verification_signer_certificate_issuer_not_found_in_master_list
		)
		assertEquals(
			context.getString(R.string.master_list_loading),
			card().summary()
		)
		assertFalse(card().shows(R.id.add_certificate))
		assertFalse(card().shows(R.id.load_master_list))
		loadingChecked.countDown()

		waitFor { card().summary() == failed }
		assertEquals(1, downloads.get())
		assertTrue(card().shows(R.id.add_certificate))
		assertTrue(card().shows(R.id.load_master_list))

		isOffline = false
		card().findViewById<View>(R.id.load_master_list).performClick()
		waitFor { card().summary() == unknown }
		assertEquals(2, downloads.get())
		assertTrue(card().shows(R.id.add_certificate))
		assertFalse(card().shows(R.id.load_master_list))
		assertNotNull(lists.german())
	}

	@Test
	fun loadsListForUnknownIssuer() {
		val scan = sealOf(certify(ISSUER))
		isOffline = true
		launch<DecodeActivity>(scan) {
			checkDownload { it.findViewById(R.id.seal_status) }
		}
		// Not again for the next seal.
		launch<DecodeActivity>(scan) {
			settle()
			assertEquals(2, downloads.get())
		}
	}

	@Test
	fun loadsListInResultSheet() {
		isOffline = true
		launch<ResultSheetActivity>(sealOf(certify(ISSUER))) {
			checkDownload {
				checkNotNull(
					ShadowDialog.getLatestDialog().findViewById(R.id.seal_status)
				)
			}
		}
	}

	@Test
	fun doesNotLoadListIfItCannotHelp() {
		for (scan in listOf(
			// Has issued itself.
			sealOf(certify(SIGNER)),
			Scan("Hello", null, BarcodeFormat.QRCode)
		)) {
			launch<DecodeActivity>(scan) {
				settle()
			}
		}
		assertEquals(0, downloads.get())
		assertNull(lists.german())
	}

	private companion object {
		const val CURVE = "brainpoolP256r1"
		const val ISSUER = "C=UT,CN=Utopia CSCA"
		const val SIGNER = "C=UT,CN=AB"
		const val DATE = "2026-06-01"
	}
}
