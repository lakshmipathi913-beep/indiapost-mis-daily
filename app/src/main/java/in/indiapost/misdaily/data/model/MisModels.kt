package `in`.indiapost.misdaily.data.model

import kotlinx.serialization.Serializable

/**
 * Reference endpoints integrated by IndiaPost MIS Daily.
 */
object ReferenceSources {
    const val CEPT_MIS_HOME = "https://mis.cept.gov.in/Default.aspx"
    const val CEPT_CBS_BASE = "https://mis.cept.gov.in/CBS/"
    const val TD_INCENTIVE_EXEC =
        "https://script.google.com/macros/s/AKfycbyO9-CFCTrbzVA9XP_K3nUNO8YVUFUpZ0bSl6_Kmh650a0TYXHRb4VbCsogJdNNKeQm/exec"
    const val PLI_RPLI_EXEC =
        "https://script.google.com/macros/s/AKfycbxE-_Amx7604E-BVtka0tn-ApiwYUNsE0rUsbFKcwJky7XomPVoH8zrtNSpQ8UxzvkD4Q/exec"
    const val DEFAULT_GITHUB_FEED_URL =
        "https://raw.githubusercontent.com/lakshmipathi913-beep/indiapost-mis-daily/main/data/latest.json"
}

/**
 * All 20 CBS reports discovered on mis.cept.gov.in/CBS/CBSTrans3.aspx.
 */
enum class MisReportType(
    val id: String,
    val title: String,
    val pagePath: String,
    val hasModeRadio: Boolean = false
) {
    PRODUCT_WISE_AC("product_wise_ac", "Product Wise A/C Report", "CBSTrans3.aspx", hasModeRadio = true),
    TXN_SUMMARY("txn_summary", "Transaction Summary Report", "CBSReports.aspx"),
    DBT("dbt", "DBT Report", "CBSTrans1.aspx"),
    APY_PMSBY_PMJJY("apy_pmsby_pmjjy", "APY / PMSBY / PMJJY Report", "CBSTrans10.aspx"),
    EKYC("ekyc", "e-KYC Report", "CBSTrans21.aspx"),
    AADHAAR_SEEDING("aadhaar_seeding", "Aadhaar Seeding / Deseeding", "CBSTrans15.aspx"),
    ATM_CARD_COUNT("atm_card_count", "ATM Card Count Report", "atm_cardcnt.aspx"),
    ATM_TXN("atm_txn", "ATM Transaction Report", "CBSTrans5.aspx"),
    CHANNEL_TXN("channel_txn", "Channel Transaction Report", "CBSTrans8.aspx"),
    IB_MB_REG("ib_mb_reg", "Internet / Mobile Banking Reg.", "CBSTrans2.aspx"),
    NIL_TXN("nil_txn", "Nil Transaction Office Report", "CBSTrans6.aspx"),
    PAN_VALIDATION("pan_validation", "PAN Validation Report", "CBSTrans7.aspx"),
    MSSC("mssc", "MSSC Report", "CBSTrans18.aspx"),
    CIF_UPDATION("cif_updation", "CIF Updation Report", "CBSTrans19.aspx"),
    BO_NOT_OPENED("bo_not_opened", "BO Account not Opened at AO", "CBSTrans20.aspx"),
    SILENT_AC("silent_ac", "Silent Account Report", "CBSTrans9.aspx"),
    LIVE_AC("live_ac", "Live Accounts / Certificates", "CBSTrans11.aspx"),
    LIVE_AC_WOMEN("live_ac_women", "Live A/Cs (Women & Children)", "CBSTrans17.aspx"),
    SILENT_REVIVAL("silent_revival", "Silent Account Revival Report", "CBSTrans4.aspx"),
    SCWF_CLOSED("scwf_closed", "SCWF Account Closed Report", "CBSTrans13.aspx");

    companion object {
        val defaultDailyReports: List<MisReportType> = listOf(
            PRODUCT_WISE_AC,
            TXN_SUMMARY,
            DBT,
            APY_PMSBY_PMJJY,
            EKYC
        )

        fun fromId(id: String): MisReportType =
            entries.firstOrNull { it.id == id } ?: PRODUCT_WISE_AC
    }
}

enum class ProductAcMode(val radioValue: String, val label: String) {
    ACO("ACO", "Accounts Opened"),
    ACC("ACC", "Accounts Closed"),
    NET("NET", "Net Addition")
}

object IndiaPostCircles {
    val allCircles: List<String> = listOf(
        "Select Circle",
        "Andhra Pradesh Circle",
        "Assam Circle",
        "Bihar Circle",
        "Chattisgarh Circle",
        "Delhi Circle",
        "Gujarat Circle",
        "Haryana Circle",
        "Himachal Pradesh Circle",
        "Jammu Kashmir Circle",
        "Jharkhand Circle",
        "Karnataka Circle",
        "Kerala Circle",
        "Madhya Pradesh Circle",
        "Maharashtra Circle",
        "North Eastern Circle",
        "Odisha Circle",
        "Punjab Circle",
        "Rajasthan Circle",
        "Tamilnadu Circle",
        "Uttar Pradesh Circle",
        "Uttarakhand Circle",
        "West Bengal Circle",
        "Telangana Circle"
    )
}

@Serializable
data class MisTablePayload(
    val reportId: String,
    val reportTitle: String,
    val circle: String,
    val region: String,
    val mode: String,
    val dataUpdatedUpto: String,
    val reportHeader: String,
    val headers: List<String>,
    val rows: List<List<String>>,
    val extractedAtIso: String
)

@Serializable
data class TdTopBo(
    val rank: Int,
    val boName: String,
    val soName: String = "",
    val accounts: Int = 0,
    val depositAmount: Double = 0.0,
    val incentiveAmount: Double = 0.0
)

@Serializable
data class TdPortalSnapshot(
    val title: String = "TD Commission BPM Incentive",
    val monthLabel: String = "",
    val totalAccounts: Int = 0,
    val depositMobilized: Double = 0.0,
    val grossIncentive: Double = 0.0,
    val netPayable: Double = 0.0,
    val statusText: String = "",
    val topBos: List<TdTopBo> = emptyList(),
    val officeRows: List<Map<String, String>> = emptyList(),
    val extractedAtIso: String = ""
)

@Serializable
data class PliTopBo(
    val rank: Int,
    val label: String,
    val amount: Double = 0.0
)

@Serializable
data class PliPortalSnapshot(
    val title: String = "BO-Wise PLI / RPLI Premium Viewer",
    val availableRange: String = "",
    val metaStatus: String = "",
    val dueHeadline: String = "",
    val totalPolicies: Int = 0,
    val initialCount: Int = 0,
    val initialAmount: Double = 0.0,
    val renewalCount: Int = 0,
    val renewalAmount: Double = 0.0,
    val grandTotal: Double = 0.0,
    val topBos: List<String> = emptyList(),
    val soList: List<String> = emptyList(),
    val extractedAtIso: String = ""
)

@Serializable
data class DailyFeedBundle(
    val generatedAtIso: String = "",
    val circle: String = "Andhra Pradesh Circle",
    val misReports: List<MisTablePayload> = emptyList(),
    val tdIncentive: TdPortalSnapshot? = null,
    val pliRpli: PliPortalSnapshot? = null
)

data class AppSettings(
    val selectedCircle: String = "Andhra Pradesh Circle",
    val selectedRegion: String = "Select Region",
    val autoSyncEnabled: Boolean = true,
    val syncHourIst: Int = 9,
    val syncMinuteIst: Int = 0,
    val notificationsEnabled: Boolean = true,
    val githubFeedUrl: String = ReferenceSources.DEFAULT_GITHUB_FEED_URL
)
