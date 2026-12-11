package de.markusfisch.android.binaryeye.content

import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.content.IdbVerifier.loadMasterListCertificates
import de.tsenger.vdstools.DataEncoder
import de.tsenger.vdstools.Verifier
import de.tsenger.vdstools.generic.Seal
import de.tsenger.vdstools.idb.IdbSeal
import de.tsenger.vdstools.vds.VdsSeal
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import de.tsenger.vdstools.generic.SealParser as VdsSealParser

// Signed sample seals and certificates from vdstools, see
// src/test/resources/vds/README.md. These run the BouncyCastle code
// paths the app uses to verify seals.
@RunWith(RobolectricTestRunner::class)
class SealVerificationTest {
	private val context = RuntimeEnvironment.getApplication()

	private fun resource(name: String): ByteArray = checkNotNull(
		javaClass.getResourceAsStream("/vds/$name")
	) { "missing test resource $name" }.use { it.readBytes() }

	private fun hexResource(name: String) = String(resource(name)).trim().hexToByteArray()

	private fun certificate(name: String) = CertificateFactory
		.getInstance("X.509", BouncyCastleProvider())
		.generateCertificate(resource(name).inputStream()) as X509Certificate

	// Parse like the app's SealParser does.
	private fun parse(bytes: ByteArray): Seal =
		VdsSealParser().parse(bytes.toString(Charsets.ISO_8859_1))

	private fun verify(
		signedBytes: ByteArray,
		seal: Seal,
		certificate: X509Certificate
	): Verifier.Result = Verifier(
		signedBytes,
		checkNotNull(seal.signatureInfo).plainSignatureBytes,
		certificate.publicKey.encoded,
		checkNotNull(IdbVerifier.curveNameFrom(certificate))
	).verify()

	@Test
	fun verifiesSignedVdsSeals() {
		for ((seal, signer, curve) in listOf(
			Triple("resident_permit.hex", "UTTS5B", "brainpoolP256r1"),
			Triple("visa_224bit.hex", "DETS32", "brainpoolP224r1"),
		)) {
			val vds = parse(hexResource(seal))
			assertTrue(seal, vds is VdsSeal)
			assertEquals(seal, signer, vds.signerCertReference)
			val certificate = certificate("sealgen_$signer.crt")
			assertEquals(seal, curve, IdbVerifier.curveNameFrom(certificate))
			assertEquals(
				seal,
				Verifier.Result.SignatureValid,
				verify(checkNotNull(vds.signedBytes), vds, certificate)
			)
		}
	}

	@Test
	fun verifiesSignedIdbSeal() {
		val idb = parse(resource("substitute_identity_document.idb"))
		assertTrue(idb is IdbSeal)
		val certificate = certificate("sealgen_UTTS5B.crt")
		assertEquals(
			DataEncoder.buildCertificateReference(certificate.encoded)
				.toHexString(),
			checkNotNull(idb.signerCertReference).lowercase()
		)
		assertEquals(
			Verifier.Result.SignatureValid,
			verify(checkNotNull(idb.signedBytes), idb, certificate)
		)
	}

	@Test
	fun rejectsTamperedSeals() {
		val vds = parse(hexResource("resident_permit.hex"))
		val tampered = checkNotNull(vds.signedBytes).copyOf().also {
			it[it.size - 1] = (it[it.size - 1].toInt() xor 1).toByte()
		}
		assertEquals(
			Verifier.Result.SignatureInvalid,
			verify(tampered, vds, certificate("sealgen_UTTS5B.crt"))
		)
	}

	@Test
	fun loadsGermanMasterList() {
		val certificates = context.loadMasterListCertificates()
		assertFalse(certificates.isEmpty())
		assertTrue(certificates.all { it.subjectX500Principal.name.isNotEmpty() })
	}

	@Test
	fun reportsSignerMissingFromMasterList() {
		// Test certificates aren't in the German master list.
		val fields = checkNotNull(
			SealParser.parse(context, resource("substitute_identity_document.idb"))
		)
		assertEquals(
			context.getString(
				R.string.idb_verification_signer_certificate_issuer_not_found_in_master_list
			),
			fields.first { it.name == R.string.idb_verification }.value
		)
	}
}
