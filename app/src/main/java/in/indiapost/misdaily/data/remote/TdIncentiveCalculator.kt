package `in`.indiapost.misdaily.data.remote

import kotlin.math.roundToLong

/**
 * Pure-Kotlin port of the India Post POSB TD Commission BPM Incentive rates
 * defined in the TD Incentive Bill Generator reference portal:
 * - TD1 (TDIP1, 1-Year): 0.5%
 * - TD2 (TDIP2, 2-Year): 1.0%
 * - TD3 (TDIP3, 3-Year): 1.0%
 * - TD5 (TDIP5, 5-Year): 2.0%
 */
object TdIncentiveCalculator {
    enum class TdScheme(val code: String, val label: String, val rate: Double) {
        TD1("TD1", "Term Deposit 1-Year (TDIP1)", 0.005),
        TD2("TD2", "Term Deposit 2-Year (TDIP2)", 0.010),
        TD3("TD3", "Term Deposit 3-Year (TDIP3)", 0.010),
        TD5("TD5", "Term Deposit 5-Year (TDIP5)", 0.020)
    }

    data class BillCalculation(
        val grossIncentive: Double,
        val tdsDeduction: Double,
        val netPayable: Double
    )

    fun calculate(
        td1Deposit: Double,
        td2Deposit: Double,
        td3Deposit: Double,
        td5Deposit: Double,
        tdsRate: Double = 0.0
    ): BillCalculation {
        val gross = td1Deposit * TdScheme.TD1.rate +
            td2Deposit * TdScheme.TD2.rate +
            td3Deposit * TdScheme.TD3.rate +
            td5Deposit * TdScheme.TD5.rate
        val grossRounded = (gross * 100.0).roundToLong() / 100.0
        val tdsRounded = ((grossRounded * tdsRate) * 100.0).roundToLong() / 100.0
        val netRounded = ((grossRounded - tdsRounded) * 100.0).roundToLong() / 100.0
        return BillCalculation(
            grossIncentive = grossRounded,
            tdsDeduction = tdsRounded,
            netPayable = netRounded
        )
    }
}
