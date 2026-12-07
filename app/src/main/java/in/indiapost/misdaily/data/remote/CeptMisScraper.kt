package `in`.indiapost.misdaily.data.remote

import `in`.indiapost.misdaily.data.model.MisReportType
import `in`.indiapost.misdaily.data.model.MisTablePayload
import `in`.indiapost.misdaily.data.model.ProductAcMode
import `in`.indiapost.misdaily.data.model.ReferenceSources
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Scrapes ASP.NET WebForms reports from https://mis.cept.gov.in/CBS/ without user intervention.
 */
class CeptMisScraper(
    private val baseCbsUrl: String = ReferenceSources.CEPT_CBS_BASE,
    client: OkHttpClient? = null
) {
    private val cookieStore = ConcurrentHashMap<String, MutableList<Cookie>>()

    private val httpClient: OkHttpClient = client ?: OkHttpClient.Builder()
        .cookieJar(object : CookieJar {
            override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
                val hostList = cookieStore.getOrPut(url.host) { mutableListOf() }
                cookies.forEach { incoming ->
                    hostList.removeAll { it.name == incoming.name }
                    hostList.add(incoming)
                }
            }

            override fun loadForRequest(url: HttpUrl): List<Cookie> =
                cookieStore[url.host]?.toList().orEmpty()
        })
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    data class ScrapeResult(
        val payload: MisTablePayload,
        val availableRegions: List<String>
    )

    suspend fun fetchReport(
        reportType: MisReportType,
        circle: String = "Andhra Pradesh Circle",
        region: String = "Select Region",
        mode: ProductAcMode = ProductAcMode.ACO,
        startDate: LocalDate? = null,
        endDate: LocalDate? = null
    ): ScrapeResult = withContext(Dispatchers.IO) {
        val url = baseCbsUrl.trimEnd('/') + "/" + reportType.pagePath
        val initialDoc = getDocument(url)
        val hidden1 = extractHiddenInputs(initialDoc)

        val istZone = ZoneId.of("Asia/Kolkata")
        val targetEnd = endDate ?: parseUpdatedUptoDate(initialDoc) ?: LocalDate.now(istZone).minusDays(1)
        val targetStart = startDate ?: targetEnd

        val form1 = buildPostBody(
            hidden = hidden1,
            eventTarget = if (reportType.hasModeRadio) {
                "ctl00\$ContentPlaceHolder1\$${mode.radioValue}"
            } else {
                "ctl00\$ContentPlaceHolder1\$ctl00"
            },
            circle = circle,
            region = "Select Region",
            mode = if (reportType.hasModeRadio) mode.radioValue else null,
            startDate = targetStart,
            endDate = targetEnd
        )

        var resultDoc = postDocument(url, form1)
        val regions = extractOptions(resultDoc, "ContentPlaceHolder1_RegionDropDown")

        // If a specific region was requested and exists in the populated RegionDropDown, submit again for Division breakdown
        if (region != "Select Region" && regions.contains(region)) {
            val hidden2 = extractHiddenInputs(resultDoc)
            val form2 = buildPostBody(
                hidden = hidden2,
                eventTarget = if (reportType.hasModeRadio) {
                    "ctl00\$ContentPlaceHolder1\$${mode.radioValue}"
                } else {
                    "ctl00\$ContentPlaceHolder1\$ctl00"
                },
                circle = circle,
                region = region,
                mode = if (reportType.hasModeRadio) mode.radioValue else null,
                startDate = targetStart,
                endDate = targetEnd
            )
            resultDoc = postDocument(url, form2)
        }

        val payload = parseTablePayload(
            doc = resultDoc,
            reportType = reportType,
            circle = circle,
            region = region,
            mode = if (reportType.hasModeRadio) mode.radioValue else "DEFAULT"
        )
        ScrapeResult(payload = payload, availableRegions = regions)
    }

    private fun getDocument(url: String): Document {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code} fetching $url")
            return Jsoup.parse(resp.body?.string().orEmpty(), url)
        }
    }

    private fun postDocument(url: String, body: FormBody): Document {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .post(body)
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code} posting to $url")
            return Jsoup.parse(resp.body?.string().orEmpty(), url)
        }
    }

    internal fun parseTablePayload(
        doc: Document,
        reportType: MisReportType,
        circle: String,
        region: String,
        mode: String
    ): MisTablePayload {
        val updatedUpto = doc.selectFirst("#ContentPlaceHolder1_Label2")
            ?.text()
            ?.replace("Data Updated upto:", "", ignoreCase = true)
            ?.trim()
            .orEmpty()

        val reportHeader = doc.selectFirst("#ContentPlaceHolder1_Label1")
            ?.text()
            ?.trim()
            .orEmpty()

        val table = doc.selectFirst("table#example")
            ?: doc.selectFirst("table#example1")
            ?: doc.selectFirst("div.table-responsive table")
            ?: doc.selectFirst("table.table")

        val headers = table?.select("thead th")
            ?.map { it.text().trim() }
            ?.filter { it.isNotEmpty() }
            .orEmpty()

        val rows = mutableListOf<List<String>>()
        if (table != null) {
            val dataRows = table.select("tbody tr").ifEmpty {
                table.select("tr").filter { tr ->
                    tr.parents().none { it.tagName() == "thead" || it.tagName() == "tfoot" } &&
                        tr.select("td").isNotEmpty()
                }
            }
            for (tr in dataRows) {
                val cells = tr.select("td").map { it.text().trim() }
                if (cells.isNotEmpty() && cells.any { it.isNotEmpty() }) {
                    rows.add(cells)
                }
            }
        }

        return MisTablePayload(
            reportId = reportType.id,
            reportTitle = reportType.title,
            circle = circle,
            region = region,
            mode = mode,
            dataUpdatedUpto = updatedUpto,
            reportHeader = reportHeader,
            headers = headers,
            rows = rows,
            extractedAtIso = Instant.now().toString()
        )
    }

    internal fun extractHiddenInputs(doc: Document): Map<String, String> =
        doc.select("input[type=hidden]").associate { el ->
            el.attr("name") to el.attr("value")
        }.filterKeys { it.isNotBlank() && it != "__EVENTTARGET" && it != "__EVENTARGUMENT" }

    internal fun extractOptions(doc: Document, selectId: String): List<String> =
        doc.select("select#$selectId option")
            .map { it.attr("value").ifBlank { it.text() }.trim() }
            .filter { it.isNotEmpty() }

    internal fun parseUpdatedUptoDate(doc: Document): LocalDate? {
        val raw = doc.selectFirst("#ContentPlaceHolder1_Label2")?.text().orEmpty()
        val match = Regex("(\\d{2}/\\d{2}/\\d{4})").find(raw) ?: return null
        return runCatching {
            LocalDate.parse(match.groupValues[1], DateTimeFormatter.ofPattern("dd/MM/yyyy"))
        }.getOrNull()
    }

    private fun buildPostBody(
        hidden: Map<String, String>,
        eventTarget: String,
        circle: String,
        region: String,
        mode: String?,
        startDate: LocalDate,
        endDate: LocalDate
    ): FormBody {
        val fmt = DateTimeFormatter.ofPattern("dd-MM-yyyy")
        val builder = FormBody.Builder()
        hidden.forEach { (k, v) -> builder.add(k, v) }
        builder.add("__EVENTTARGET", eventTarget)
        builder.add("__EVENTARGUMENT", "")
        builder.add("ctl00\$ContentPlaceHolder1\$CircleDropDown", circle)
        builder.add("ctl00\$ContentPlaceHolder1\$RegionDropDown", region)
        builder.add("ctl00\$ContentPlaceHolder1\$DivisionDropDown", "Select Division")
        builder.add("ctl00\$ContentPlaceHolder1\$SubDivisionDropDown", "Select SubDivision")
        builder.add("ctl00\$ContentPlaceHolder1\$startDate", startDate.format(fmt))
        builder.add("ctl00\$ContentPlaceHolder1\$endDate", endDate.format(fmt))
        if (mode != null) {
            builder.add("ctl00\$ContentPlaceHolder1\$Group1", mode)
        }
        return builder.build()
    }

    companion object {
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36"
    }
}
