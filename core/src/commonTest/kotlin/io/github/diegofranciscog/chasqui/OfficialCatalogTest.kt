package io.github.diegofranciscog.chasqui

import io.github.diegofranciscog.chasqui.catalog.Catalog
import io.github.diegofranciscog.chasqui.catalog.CatalogFormatException
import io.github.diegofranciscog.chasqui.catalog.OfficialCatalog
import io.github.diegofranciscog.chasqui.model.CodeSystem
import io.github.diegofranciscog.chasqui.model.Concept
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class OfficialCatalogTest {
    private val published = """
        {
          "version": 1,
          "checkedOn": "2026-12-24",
          "medicines": {
            "source": {"name": "Cuadro Nacional de Medicamentos Básicos", "url": "https://www.conasa.gob.ec/cuadro.pdf"},
            "readOn": "2026-12-24",
            "items": [
              {"atc": "C09CA01", "name": "Losartán", "strengths": ["50 mg", "100 mg"]},
              {"atc": "A04AD12", "name": "Aprepitant", "strengths": ["80 mg", "125 mg"]},
              {"atc": "A07CA", "name": "Sales de rehidratación oral"},
              {"atc": "G02CB03", "name": "Cabergolina", "strengths": ["0.5 mg"]},
              {"atc": "N04BC06", "name": "Cabergolina", "strengths": ["0.5 mg"]},
              {"atc": "G03AC03", "name": "Levonorgestrel", "strengths": ["0.03 mg", "52 mg"]},
              {"atc": "G03AD01", "name": "Levonorgestrel", "strengths": ["1.5 mg"]}
            ]
          },
          "safetyReports": {
            "source": {"name": "ARCSA", "url": "https://www.controlsanitario.gob.ec/reportes-de-farmacovigilancia/"},
            "readOn": "2026-12-23",
            "items": [
              {"number": 99, "title": "Antagonistas de la angiotensina II", "date": "2025-03", "atc": ["C09C", "C09D"],
               "url": "https://www.controlsanitario.gob.ec/99.pdf"},
              {"number": 118, "title": "Agonistas del receptor GLP-1", "date": "2026-11-17", "atc": ["A10BJ"],
               "url": "https://www.controlsanitario.gob.ec/118.pdf"},
              {"number": 104, "title": "Finasterida", "date": "2025-07", "url": "https://www.controlsanitario.gob.ec/104.pdf"},
              {"title": "Combinación con betametasona de uso tópico", "date": "2026-09", "general": true,
               "url": "https://www.controlsanitario.gob.ec/nota.pdf"},
              {"number": 120, "title": "Losartán y riñón", "date": "2026-12-01", "atc": ["C09CA01"],
               "url": "https://www.controlsanitario.gob.ec/120.pdf"}
            ]
          },
          "futureField": true
        }
    """

    @AfterTest
    fun backToTheListInsideTheApp() = Catalog.reset()

    @Test
    fun aNewMedicineCanBeFoundAfterInstallingTheOfficialList() {
        assertTrue(Catalog.searchMedicines("aprepitant").isEmpty())

        Catalog.install(OfficialCatalog.parse(published))

        assertEquals(listOf("80 mg", "125 mg"), Catalog.searchMedicines("aprepitant").single().strengths)
        assertEquals("Aprepitant", Catalog.nameOf(CodeSystem.ATC, "A04AD12"))
        assertEquals("Sales de rehidratación oral", Catalog.nameOf(CodeSystem.ATC, "A07CA"))
    }

    @Test
    fun medicinesThatLeftTheOfficialListKeepTheirName() {
        // Una tarjeta vieja puede traer una medicina que ya no está en el cuadro.
        Catalog.install(OfficialCatalog.parse(published))
        assertEquals("Ranitidina", Catalog.nameOf(CodeSystem.ATC, "A02BA02"))
    }

    @Test
    fun eachMedicineAppearsOnceWithEveryKnownStrength() {
        Catalog.install(OfficialCatalog.parse(published))
        val losartan = Catalog.medicines.single { it.atc == "C09CA01" }
        assertEquals(losartan.strengths.distinct(), losartan.strengths)
        assertTrue(losartan.strengths.containsAll(listOf("50 mg", "100 mg")))
    }

    @Test
    fun medicinesWithTheSameNameAreToldApartByTheirPresentation() {
        Catalog.install(OfficialCatalog.parse(published))
        val found = Catalog.searchMedicines("levonorgestrel").filter { it.name == "Levonorgestrel" }
        assertEquals(setOf<String?>("0.03 mg, 52 mg", "1.5 mg"), found.map { Catalog.presentationOf(it.toConcept()) }.toSet())
        assertEquals(1, Catalog.searchMedicines("cabergolina").size, "la misma, con la misma presentación")
        assertEquals(null, Catalog.presentationOf(Catalog.searchMedicines("aprepitant").single().toConcept()))
        assertEquals(null, Catalog.presentationOf(Concept("escrita a mano")))
    }

    @Test
    fun reportsReachTheMedicineByCodeByGroupAndByName() {
        Catalog.install(OfficialCatalog.parse(published))
        assertEquals(listOf(120, 99), Catalog.reportsFor(Concept("Losartán", CodeSystem.ATC, "C09CA01")).map { it.number })
        assertEquals(listOf(118), Catalog.reportsFor(Concept("Semaglutida", CodeSystem.ATC, "A10BJ06")).map { it.number })
        assertEquals(listOf(104), Catalog.reportsFor(Concept("finasterída")).map { it.number }, "escrita a mano, sin código")
        assertTrue(Catalog.reportsFor(Concept("Omeprazol", CodeSystem.ATC, "A02BC01")).isEmpty())
        assertTrue(Catalog.reportsFor(Concept("riñón")).isEmpty(), "una palabra suelta del título no es la medicina")
    }

    @Test
    fun aReportOfDoubtfulReachIsNeverPutNextToAMedicine() {
        Catalog.install(OfficialCatalog.parse(published))
        assertEquals(5, Catalog.official?.safetyReports?.items?.size)
        assertTrue(Catalog.reportsFor(Concept("Betametasona", CodeSystem.ATC, "H02AB01")).isEmpty())
        assertTrue(Catalog.reportsFor(Concept("betametasona")).isEmpty())
    }

    @Test
    fun onlyTheNewestReportOfTheLastThreeYearsIsShownToThePerson() {
        Catalog.install(OfficialCatalog.parse(published))
        val losartan = Concept("Losartán", CodeSystem.ATC, "C09CA01")
        assertEquals(120, Catalog.recentReport(losartan, 2026)?.number)
        assertEquals(120, Catalog.recentReport(losartan, 2029)?.number)
        assertEquals(null, Catalog.recentReport(losartan, 2030))
    }

    @Test
    fun theScreenCanTellWhereAndWhenEachListWasRead() {
        val official = OfficialCatalog.parse(published)
        assertEquals("2026-12-24", official.medicines?.readOn)
        assertEquals("2026-12-23", official.safetyReports?.readOn)
        assertEquals("Cuadro Nacional de Medicamentos Básicos", official.medicines?.source?.name)
    }

    @Test
    fun oneListCanBeMissing() {
        val official = OfficialCatalog.parse("""{"version": 1, "checkedOn": "2026-12-24"}""")
        Catalog.install(official)
        assertNotNull(Catalog.nameOf(CodeSystem.ATC, "C09CA01"))
    }

    @Test
    fun aDamagedOrForeignFileIsRejectedWhole() {
        listOf(
            "",
            "<html>404</html>",
            "[]",
            published.replace("\"version\": 1", "\"version\": 2"),
            published.replace("C09CA01", "losartan"),
            published.replace("https://www.controlsanitario.gob.ec/118.pdf", "https://ejemplo.com/118.pdf"),
            published.replace("https://www.controlsanitario.gob.ec/118.pdf", "javascript:alert(1)"),
            published.replace("https://www.controlsanitario.gob.ec/118.pdf", "https://www.controlsanitario.gob.ec@ejemplo.com/118.pdf"),
            published.replace("\"2025-07\"", "\"ayer\""),
            published.replace("Aprepitant", "x".repeat(201)),
        ).forEach { text -> assertFailsWith<CatalogFormatException>(text.take(40)) { OfficialCatalog.parse(text) } }
    }
}
