package de.markusfisch.android.binaryeye.content

import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.content.SealVerifier.loadCertificates
import de.markusfisch.android.binaryeye.keys.KeyEntry
import de.markusfisch.android.binaryeye.keys.curveNameOf
import de.markusfisch.android.binaryeye.keys.idbReference
import de.markusfisch.android.binaryeye.keys.isIssuedByAnyOf
import de.markusfisch.android.binaryeye.keys.vdsReference
import de.tsenger.vdstools.EcdsaSigner
import de.tsenger.vdstools.generic.Seal
import de.tsenger.vdstools.idb.IdbSeal
import de.tsenger.vdstools.vds.VdsSeal
import kotlinx.datetime.LocalDate
import org.bouncycastle.asn1.ASN1ObjectIdentifier
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.AlgorithmIdentifier
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo
import org.bouncycastle.asn1.x9.ECNamedCurveTable
import org.bouncycastle.cert.X509CertificateHolder
import org.bouncycastle.cert.X509v3CertificateBuilder
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.math.BigInteger
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec
import java.time.Instant
import java.util.Date
import de.tsenger.vdstools.generic.SealParser as VdsSealParser

// The sample seals and certificates are from vdstools, see
// src/test/resources/vds/README.md.
@RunWith(RobolectricTestRunner::class)
class SealVerificationTest {
	private val context = RuntimeEnvironment.getApplication()
	private val provider = BouncyCastleProvider()

	private fun resource(name: String): ByteArray = checkNotNull(
		javaClass.getResourceAsStream("/vds/$name")
	) { "missing test resource $name" }.use { it.readBytes() }

	private fun hexResource(name: String) =
		String(resource(name)).trim().hexToByteArray()

	private fun certificate(name: String) =
		X509CertificateHolder(resource(name))

	// Parse like the app's SealParser does.
	private fun parse(bytes: ByteArray): Seal =
		VdsSealParser().parse(bytes.toString(Charsets.ISO_8859_1))

	private fun parse(seal: Seal): Seal = VdsSealParser().parse(seal.rawString)

	private fun assertVerification(
		expected: SealVerification,
		seal: Seal,
		signers: List<X509CertificateHolder>,
		issuers: List<X509CertificateHolder>,
		added: List<KeyEntry> = emptyList()
	) = assertEquals(
		expected,
		SealVerifier.verify(
			seal,
			SealCertificates(signers, added) { issuers }
		).verification
	)

	private fun generateKeyPair(curve: String): KeyPair = KeyPairGenerator
		.getInstance("EC", provider)
		.apply { initialize(ECGenParameterSpec(curve)) }
		.generateKeyPair()

	// Certificates of states have the parameters of the curve in them.
	private fun KeyPair.explicitKeyInfo(): SubjectPublicKeyInfo {
		val named = SubjectPublicKeyInfo.getInstance(public.encoded)
		return SubjectPublicKeyInfo(
			AlgorithmIdentifier(
				named.algorithm.algorithm,
				ECNamedCurveTable.getByOID(
					ASN1ObjectIdentifier.getInstance(
						named.algorithm.parameters
					)
				)
			),
			named.publicKeyData.bytes
		)
	}

	private fun certify(
		subject: String,
		keyPair: KeyPair,
		issuer: String,
		issuerKeyPair: KeyPair
	) = X509CertificateHolder(X509v3CertificateBuilder(
		X500Name(issuer),
		BigInteger(SERIAL, 16),
		Date.from(Instant.parse("${FIRST_DAY}T12:00:00Z")),
		Date.from(Instant.parse("${LAST_DAY}T23:59:59Z")),
		X500Name(subject),
		keyPair.explicitKeyInfo()
	).build(
		JcaContentSignerBuilder("SHA256withECDSA")
			.setProvider(provider)
			.build(issuerKeyPair.private)
	).encoded)

	private val issuerKeyPair = generateKeyPair("brainpoolP256r1")
	private val issuer = certify(ISSUER, issuerKeyPair, ISSUER, issuerKeyPair)
	private val signerKeyPair = generateKeyPair(SIGNER_CURVE)
	private val signer = certify(SIGNER, signerKeyPair, ISSUER, issuerKeyPair)

	private fun ecdsaSigner() = EcdsaSigner(
		signerKeyPair.private.encoded,
		SIGNER_CURVE
	)

	private fun vds(date: String = FIRST_DAY) = parse(
		VdsSeal.Builder("RESIDENCE_PERMIT")
			.issuingCountry("UTO")
			.signerIdentifier("UTAB")
			.certificateReference(SERIAL)
			.issuingDate(LocalDate.parse(date))
			.sigDate(LocalDate.parse(date))
			.addMessage(
				"MRZ",
				"ATD<<RESIDORCE<<ROLAND<<<<<<<<<<<<<<\n" +
						"6525845096USA7008038M2201018<<<<<<06"
			)
			.addMessage("PASSPORT_NUMBER", "UFO001979")
			.build(ecdsaSigner())
	)

	private fun idb(embed: Boolean = false) = parse(
		IdbSeal.Builder()
			.countryIdentifier("UTO")
			.certificateReference(signer.idbReference().hexToByteArray())
			.signingDate(FIRST_DAY)
			.apply { if (embed) signerCertificate(signer.encoded) }
			.addMessage("DOCUMENT_NUMBER", "M2027")
			.build(ecdsaSigner())
	)

	@Test
	fun verifiesSealsOfIssuedSigners() {
		for (seal in listOf(vds(), vds(LAST_DAY), idb())) {
			assertVerification(
				SealVerification.VERIFIED,
				seal,
				listOf(signer),
				listOf(issuer)
			)
		}
	}

	@Test
	fun verifiesSealWithEmbeddedCertificate() {
		assertVerification(
			SealVerification.VERIFIED,
			idb(embed = true),
			listOf(),
			listOf(issuer)
		)
		assertVerification(
			SealVerification.ISSUER_UNKNOWN,
			idb(embed = true),
			listOf(),
			listOf()
		)
	}

	@Test
	fun verifiesSealsWithAddedKeys() {
		val name = "added"
		val key = signer.subjectPublicKeyInfo
		for (added in listOf(
			KeyEntry(name, key, signer),
			KeyEntry(name, key)
		)) {
			for (seal in listOf(vds(), idb())) {
				assertVerification(
					SealVerification.VERIFIED_BY_ADDED_KEY,
					seal,
					listOf(),
					listOf(),
					listOf(added)
				)
			}
		}
		// It doesn't matter who has added an official certificate.
		assertVerification(
			SealVerification.VERIFIED,
			vds(),
			listOf(),
			listOf(issuer),
			listOf(KeyEntry(name, key, signer))
		)
		assertVerification(
			SealVerification.SIGNER_MISSING,
			vds(),
			listOf(),
			listOf(),
			listOf(KeyEntry(name, issuer.subjectPublicKeyInfo))
		)
	}

	@Test
	fun reportsMissingSigner() {
		for (seal in listOf(vds(), idb())) {
			assertVerification(
				SealVerification.SIGNER_MISSING,
				seal,
				listOf(),
				listOf(issuer)
			)
		}
	}

	@Test
	fun rejectsSignerWithForgedIssuer() {
		// Has the name of the issuer, but not its signature.
		val forged = certify(SIGNER, signerKeyPair, ISSUER, signerKeyPair)
		assertVerification(
			SealVerification.ISSUER_UNKNOWN,
			vds(),
			listOf(forged),
			listOf(issuer)
		)
	}

	@Test
	fun rejectsSealSignedOutsideOfValidity() {
		for (date in listOf("2025-12-31", "2027-01-01")) {
			assertVerification(
				SealVerification.SIGNER_INVALID,
				vds(date),
				listOf(signer),
				listOf(issuer)
			)
		}
	}

	@Test
	fun rejectsTamperedSeals() {
		val bytes = vds().encoded
		// The last byte of the passport number, before the signature.
		val number = bytes.size - 2 * 28 - 3
		bytes[number] = (bytes[number].toInt() xor 1).toByte()
		assertVerification(
			SealVerification.SIGNATURE_INVALID,
			parse(bytes),
			listOf(signer),
			listOf(issuer)
		)
	}

	@Test
	fun findsSignersOfSampleSeals() {
		for ((seal, name) in listOf(
			hexResource("resident_permit.hex") to "sealgen_UTTS5B.crt",
			hexResource("visa_224bit.hex") to "sealgen_DETS32.crt",
			resource("substitute_identity_document.idb") to "sealgen_UTTS5B.crt"
		)) {
			// Their issuer isn't a state.
			assertVerification(
				SealVerification.ISSUER_UNKNOWN,
				parse(seal),
				listOf(certificate(name)),
				context.loadCertificates().issuers
			)
		}
	}

	@Test
	fun bundledSignersAreIssuedByBundledIssuers() {
		val certificates = context.loadCertificates()
		assertFalse(certificates.signers.isEmpty())
		for (signer in certificates.signers) {
			val name = signer.vdsReference()
			assertTrue(name, signer.isIssuedByAnyOf(certificates.issuers))
			assertNotNull(
				name,
				curveNameOf(signer.subjectPublicKeyInfo.algorithm)
			)
		}
	}

	@Test
	fun parserReportsVerificationOfVdsAndIdb() {
		for (seal in listOf(
			hexResource("resident_permit.hex"),
			resource("substitute_identity_document.idb")
		)) {
			assertEquals(
				context.getString(SealVerification.SIGNER_MISSING.labelResId),
				checkNotNull(SealParser.parse(context, seal)).fields
					.first { it.name == R.string.idb_verification }.value
			)
		}
	}

	private companion object {
		const val ISSUER = "C=UT,CN=Utopia CSCA"
		const val SIGNER = "C=UT,CN=AB"
		const val SIGNER_CURVE = "brainpoolP224r1"
		const val SERIAL = "5b"
		const val FIRST_DAY = "2026-01-01"
		const val LAST_DAY = "2026-12-31"
	}
}
