package io.github.diegofranciscog.chasqui

import io.github.diegofranciscog.chasqui.card.CardCode
import io.github.diegofranciscog.chasqui.card.DeviceKey
import io.github.diegofranciscog.chasqui.card.EmergencyCardBuilder
import io.github.diegofranciscog.chasqui.card.HealthCard
import io.github.diegofranciscog.chasqui.card.HealthCardException
import io.github.diegofranciscog.chasqui.card.Origin
import io.github.diegofranciscog.chasqui.card.PublicJwk
import io.github.diegofranciscog.chasqui.codec.InflateException
import io.github.diegofranciscog.chasqui.codec.deflateRaw
import io.github.diegofranciscog.chasqui.codec.fromBase64Url
import io.github.diegofranciscog.chasqui.codec.inflateRaw
import io.github.diegofranciscog.chasqui.codec.toBase64Url
import io.github.diegofranciscog.chasqui.demo.DemoPatient
import io.github.diegofranciscog.chasqui.fhir.SummaryBundle
import io.github.diegofranciscog.chasqui.fhir.SummaryReader
import io.github.diegofranciscog.chasqui.model.Concept
import io.github.diegofranciscog.chasqui.model.Medication
import kotlinx.coroutines.test.runTest
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class HealthCardTest {
    private val now = 1_798_131_600L

    @Test
    fun patientCardOpensWithoutInternet() = runTest {
        val jws = HealthCard.issue(SummaryBundle.compact(DemoPatient), DeviceKey.generate(), now)
        val card = HealthCard.open(CardCode.decode(CardCode.encode(jws)), now)
        assertEquals(Origin.PATIENT, card.origin)
        assertEquals(now, card.issuedAt)
        assertEquals("Rosa Elena", SummaryReader.read(card.bundleJson).summary.person.givenName)
    }

    @Test
    fun decimalsOfTheLabReportSurviveTheSignature() = runTest {
        val card = HealthCard.open(HealthCard.issue(SummaryBundle.compact(DemoPatient), DeviceKey.generate(), now), now)
        assertEquals(listOf("7.1", "0.90", "96"), SummaryReader.read(card.bundleJson).summary.results.map { it.value })
    }

    @Test
    fun anyChangeBreaksTheSignature() = runTest {
        val jws = HealthCard.issue(SummaryBundle.compact(DemoPatient), DeviceKey.generate(), now)
        val (header, _, signature) = jws.split('.')
        val other = HealthCard.issue(SummaryBundle.compact(DemoPatient.copy(allergies = emptyList())), DeviceKey.generate(), now)
        val forged = "$header.${other.split('.')[1]}.$signature"
        assertFailsWith<HealthCardException> { HealthCard.open(forged, now) }
    }

    @Test
    fun aCardCannotPretendToBeAHospital() = runTest {
        val key = DeviceKey.generate()
        val own = HealthCard.issue(SummaryBundle.compact(DemoPatient), key, now)
        val hospital = "https://hospital.example"
        val payload = inflateRaw(own.split('.')[1].fromBase64Url()).decodeToString().replace(HealthCard.SELF_ISSUER, hospital)
        val signed = own.split('.')[0] + "." + deflateRaw(payload.encodeToByteArray()).toBase64Url()
        val jws = signed + "." + key.sign(signed.encodeToByteArray()).toBase64Url()

        assertEquals(Origin.UNVERIFIED, HealthCard.open(jws, now).origin)
        assertEquals(Origin.TRUSTED_ISSUER, HealthCard.open(jws, now, mapOf(hospital to listOf(key.publicJwk))).origin)

        val real = DeviceKey.generate().publicJwk.copy(kid = key.publicJwk.kid)
        assertFailsWith<HealthCardException>("misma huella, otra clave") {
            HealthCard.open(jws, now, mapOf(hospital to listOf(real)))
        }
    }

    @Test
    fun rejectsFutureCardsAndDamagedText() = runTest {
        val jws = HealthCard.issue(SummaryBundle.compact(DemoPatient), DeviceKey.generate(), now)
        assertFailsWith<HealthCardException> { HealthCard.open(jws, now - 3600) }
        listOf("", "a.b", "a.b.c", jws.dropLast(4), "shc:/").forEach {
            assertFailsWith<HealthCardException>(it) { HealthCard.open(it, now) }
        }
        listOf("hola", "shc:/123", "shc:/1/2/5676", "shc:/99", "shc:/12a4").forEach {
            assertFailsWith<HealthCardException>(it) { CardCode.decode(it) }
        }
    }

    @Test
    fun keysCanBeSavedAndRestored() = runTest {
        val key = DeviceKey.generate()
        val restored = DeviceKey.import(key.exportPrivate(), key.exportPublic())
        assertEquals(key.publicJwk, restored.publicJwk)
        val jws = HealthCard.issue(SummaryBundle.compact(DemoPatient), restored, now)
        assertEquals(Origin.PATIENT, HealthCard.open(jws, now).origin)
    }

    @Test
    fun thumbprintMatchesAnIndependentCalculation() = runTest {
        // Clave de ejemplo del RFC 7517, apéndice A.1. La huella se calculó aparte con hashlib de Python.
        val jwk = PublicJwk(
            kty = "EC",
            crv = "P-256",
            x = "MKBCTNIcKUSDii11ySs3526iDZ8AiTo7Tu6KPAqv7D4",
            y = "4Etl6SRW2YiLUrN5vfvVHuhp7x8PxltmWWlbbM4IFyM",
        )
        assertEquals("cn-I_WNMClehiVp51i_0VpOENW1upEerA8sEam5hn-s", jwk.thumbprint())
    }

    @Test
    fun demoPatientFitsWithoutLeavingAnythingOut() = runTest {
        val card = EmergencyCardBuilder.build(DemoPatient, DeviceKey.generate(), now)
        assertTrue(card.jws.length <= CardCode.SCREEN_JWS, "${card.jws.length}")
        assertEquals(0, card.omitted.total)
    }

    @Test
    fun trimsTheLeastUrgentFirstAndNeverTheCriticalPart() = runTest {
        val key = DeviceKey.generate()
        val full = EmergencyCardBuilder.build(DemoPatient, key, now, Int.MAX_VALUE)
        assertEquals(0, full.omitted.total)
        val tight = EmergencyCardBuilder.build(DemoPatient, key, now, full.jws.length - 60)
        assertTrue(tight.omitted.immunizations > 0)
        val read = SummaryReader.read(HealthCard.open(tight.jws, now).bundleJson).summary
        assertEquals(DemoPatient.allergies.size, read.allergies.size)
        assertEquals(DemoPatient.medications.size, read.medications.size)

        val random = Random(7)
        val many = DemoPatient.copy(
            medications = List(60) { Medication("m$it", Concept("Medicina ${random.nextLong()}"), dosage = "${random.nextLong()}") },
        )
        assertFailsWith<HealthCardException> { EmergencyCardBuilder.build(many, key, now) }
    }

    @Test
    fun compressionRoundTripsAndStopsBombs() = runTest {
        val random = Random(42)
        listOf(ByteArray(0), byteArrayOf(1), random.nextBytes(5_000), ByteArray(200_000)).forEach {
            assertContentEquals(it, inflateRaw(deflateRaw(it)))
        }
        val bomb = deflateRaw(ByteArray(300_000))
        assertTrue(bomb.size < 1_000)
        assertFailsWith<InflateException> { inflateRaw(bomb, maxBytes = 100_000) }
        assertFailsWith<InflateException> { inflateRaw(random.nextBytes(64)) }
        assertFailsWith<InflateException> { inflateRaw(deflateRaw(random.nextBytes(500)).copyOf(200)) }
    }
}
