package `in`.indiapost.misdaily

import `in`.indiapost.misdaily.data.model.MisReportType
import `in`.indiapost.misdaily.data.model.ProductAcMode
import `in`.indiapost.misdaily.data.remote.CeptMisScraper
import `in`.indiapost.misdaily.data.remote.TdIncentiveCalculator
import `in`.indiapost.misdaily.worker.SyncScheduler
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class MisDailyUnitTests {

    @Test
    fun tdIncentiveCalculator_computesOfficialRatesCorrectly() {
        // TD1: 0.5%, TD2: 1.0%, TD3: 1.0%, TD5: 2.0%
        val res = TdIncentiveCalculator.calculate(
            td1Deposit = 100_000.0, // 500
            td2Deposit = 50_000.0,  // 500
            td3Deposit = 25_000.0,  // 250
            td5Deposit = 100_000.0, // 2000
            tdsRate = 0.0
        )
        assertEquals(3250.0, res.grossIncentive, 0.001)
        assertEquals(0.0, res.tdsDeduction, 0.001)
        assertEquals(3250.0, res.netPayable, 0.001)
    }

    @Test
    fun syncScheduler_computesNextRunInAsiaKolkata() {
        val zone = ZoneId.of("Asia/Kolkata")
        val before9 = ZonedDateTime.of(2026, 12, 7, 8, 30, 0, 0, zone)
        val after9 = ZonedDateTime.of(2026, 12, 7, 10, 0, 0, 0, zone)

        val delayBefore = SyncScheduler.computeInitialDelayMillis(9, 0, before9)
        val delayAfter = SyncScheduler.computeInitialDelayMillis(9, 0, after9)

        assertEquals(30 * 60 * 1000L, delayBefore)
        assertEquals(23 * 60 * 60 * 1000L, delayAfter)
    }

    @Test
    fun ceptMisScraper_parsesAspNetViewStateAndDataTable() = runTest {
        val server = MockWebServer()
        val initialHtml = """
            <html><body>
            <form method="post" action="./CBSTrans3.aspx">
              <input type="hidden" name="__VIEWSTATE" value="VS_TOKEN_1" />
              <input type="hidden" name="__VIEWSTATEGENERATOR" value="GEN_1" />
              <input type="hidden" name="__EVENTVALIDATION" value="EV_1" />
              <span id="ContentPlaceHolder1_Label2">Data Updated upto: 06/12/2026</span>
            </form>
            </body></html>
        """.trimIndent()

        val postResultHtml = """
            <html><body>
            <form method="post" action="./CBSTrans3.aspx">
              <span id="ContentPlaceHolder1_Label2">Data Updated upto: 06/12/2026</span>
              <span id="ContentPlaceHolder1_Label1">Product wise A/C Report Dated: 06-12-2026 - 06-12-2026</span>
              <select id="ContentPlaceHolder1_RegionDropDown">
                <option value="Select Region">Select Region</option>
                <option value="Guntur Amaravathi Region">Guntur Amaravathi Region</option>
                <option value="Kurnool Region">Kurnool Region</option>
              </select>
              <table id="example" class="table table-bordered">
                <thead>
                  <tr><th>Name</th><th>MIS</th><th>RD</th><th>TD</th></tr>
                </thead>
                <tbody>
                  <tr><td>Guntur Amaravathi Region</td><td>38</td><td>1627</td><td>923</td></tr>
                  <tr><td>Kurnool Region</td><td>54</td><td>2647</td><td>868</td></tr>
                </tbody>
              </table>
            </form>
            </body></html>
        """.trimIndent()

        server.enqueue(MockResponse().setBody(initialHtml))
        server.enqueue(MockResponse().setBody(postResultHtml))
        server.start()

        try {
            val scraper = CeptMisScraper(baseCbsUrl = server.url("/CBS/").toString())
            val res = scraper.fetchReport(
                reportType = MisReportType.PRODUCT_WISE_AC,
                circle = "Andhra Pradesh Circle",
                region = "Select Region",
                mode = ProductAcMode.ACO,
                startDate = LocalDate.of(2026, 12, 6),
                endDate = LocalDate.of(2026, 12, 6)
            )
            assertEquals("06/12/2026", res.payload.dataUpdatedUpto)
            assertEquals(listOf("Name", "MIS", "RD", "TD"), res.payload.headers)
            assertEquals(2, res.payload.rows.size)
            assertEquals("Guntur Amaravathi Region", res.payload.rows[0][0])
            assertEquals("923", res.payload.rows[0][3])
            assertTrue(res.availableRegions.contains("Kurnool Region"))

            val req1 = server.takeRequest()
            val req2 = server.takeRequest()
            assertEquals("GET", req1.method)
            assertEquals("POST", req2.method)
            val posted = req2.body.readUtf8()
            assertTrue(posted.contains("VS_TOKEN_1"))
            assertTrue(posted.contains("Andhra+Pradesh+Circle") || posted.contains("Andhra%20Pradesh%20Circle"))
        } finally {
            server.shutdown()
        }
    }
}
