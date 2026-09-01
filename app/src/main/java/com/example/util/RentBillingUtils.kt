package com.example.util

import com.example.data.model.BillEntity
import com.example.data.model.RenterEntity
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.roundToInt

data class BillingPeriodResult(
    val startDateFormatted: String, // e.g. "15th Aug 2026"
    val endDateFormatted: String,   // e.g. "1st Sep 2026" or "25th Sep 2026"
    val periodDisplay: String,      // e.g. "15th Aug 2026 to 1st Sep 2026"
    val isProrated: Boolean,        // true if prorated mid-month
    val totalDaysInMonth: Int,      // e.g. 31
    val occupiedDays: Int,          // e.g. 17
    val calculatedRent: Double,     // Prorated or full monthly rent
    val cycleLabel: String          // "Option A (1st of Month)" or "Option B (Custom Move-in Date)"
)

object RentBillingUtils {

    fun getOrdinal(day: Int): String {
        if (day in 11..13) return "${day}th"
        return when (day % 10) {
            1 -> "${day}st"
            2 -> "${day}nd"
            3 -> "${day}rd"
            else -> "${day}th"
        }
    }

    private val MONTH_NAMES = arrayOf(
        "Aug", "Sep", "Oct", "Nov", "Dec", "Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul"
    )

    private val MONTH_MAP = mapOf(
        0 to "Jan", 1 to "Feb", 2 to "Mar", 3 to "Apr", 4 to "May", 5 to "Jun",
        6 to "Jul", 7 to "Aug", 8 to "Sep", 9 to "Oct", 10 to "Nov", 11 to "Dec"
    )

    /**
     * Parse moveInDate string into Calendar object.
     * Supports: "15 Aug 2026", "2026-08-15", "15/08/2026", "15-08-2026"
     */
    fun parseDate(dateStr: String): Calendar {
        val cal = Calendar.getInstance()
        if (dateStr.isBlank()) return cal

        val formats = listOf(
            "dd MMM yyyy", "d MMM yyyy",
            "yyyy-MM-dd",
            "dd/MM/yyyy", "d/M/yyyy",
            "dd-MM-yyyy", "d-M-yyyy"
        )

        for (fmt in formats) {
            try {
                val sdf = SimpleDateFormat(fmt, Locale.ENGLISH)
                sdf.isLenient = false
                val date = sdf.parse(dateStr.trim())
                if (date != null) {
                    cal.time = date
                    return cal
                }
            } catch (_: Exception) {}
        }
        return cal
    }

    /**
     * Calculates the exact billing cycle date range, rent amount (prorated if applicable),
     * and human-readable period display string based on Option A or Option B.
     */
    fun calculateBillingPeriod(
        renter: RenterEntity,
        selectedMonthYearStr: String = ""
    ): BillingPeriodResult {
        val moveInCal = parseDate(renter.moveInDate)
        val moveInDay = moveInCal.get(Calendar.DAY_OF_MONTH)
        val moveInMonth = moveInCal.get(Calendar.MONTH) // 0-indexed
        val moveInYear = moveInCal.get(Calendar.YEAR)

        // Target month & year
        val targetCal = Calendar.getInstance()
        if (selectedMonthYearStr.isNotBlank()) {
            val parsedTarget = parseMonthYear(selectedMonthYearStr)
            if (parsedTarget != null) {
                targetCal.time = parsedTarget.time
            }
        }

        val targetMonth = targetCal.get(Calendar.MONTH)
        val targetYear = targetCal.get(Calendar.YEAR)

        if (renter.rentCycleType == "MOVE_IN_DATE") {
            // ========================================================
            // OPTION B: Custom Anniversary Date (Move-In Date each month)
            // ========================================================
            val startCal = Calendar.getInstance().apply {
                set(Calendar.YEAR, targetYear)
                set(Calendar.MONTH, targetMonth)
                val maxDays = getActualMaximum(Calendar.DAY_OF_MONTH)
                set(Calendar.DAY_OF_MONTH, moveInDay.coerceAtMost(maxDays))
            }

            val endCal = (startCal.clone() as Calendar).apply {
                add(Calendar.MONTH, 1)
                val maxDays = getActualMaximum(Calendar.DAY_OF_MONTH)
                set(Calendar.DAY_OF_MONTH, moveInDay.coerceAtMost(maxDays))
            }

            val startDay = startCal.get(Calendar.DAY_OF_MONTH)
            val startMonthStr = MONTH_MAP[startCal.get(Calendar.MONTH)] ?: "Jan"
            val startYear = startCal.get(Calendar.YEAR)

            val endDay = endCal.get(Calendar.DAY_OF_MONTH)
            val endMonthStr = MONTH_MAP[endCal.get(Calendar.MONTH)] ?: "Jan"
            val endYear = endCal.get(Calendar.YEAR)

            val startDateFmt = "${getOrdinal(startDay)} $startMonthStr $startYear"
            val endDateFmt = "${getOrdinal(endDay)} $endMonthStr $endYear"
            val periodDisplay = "$startDateFmt to $endDateFmt"

            return BillingPeriodResult(
                startDateFormatted = startDateFmt,
                endDateFormatted = endDateFmt,
                periodDisplay = periodDisplay,
                isProrated = false,
                totalDaysInMonth = startCal.getActualMaximum(Calendar.DAY_OF_MONTH),
                occupiedDays = startCal.getActualMaximum(Calendar.DAY_OF_MONTH),
                calculatedRent = renter.monthlyRent,
                cycleLabel = "Option B (Anniversary Cycle)"
            )
        } else {
            // ========================================================
            // OPTION A: 1st of Every Month
            // ========================================================
            val isFirstMoveInMonth = (targetYear == moveInYear && targetMonth == moveInMonth)

            if (isFirstMoveInMonth && moveInDay > 1) {
                // Mid-month move-in prorated bill covering move-in date to 1st of next month
                val startCal = moveInCal
                val daysInMonth = startCal.getActualMaximum(Calendar.DAY_OF_MONTH)
                val occupiedDays = (daysInMonth - moveInDay + 1).coerceAtLeast(1)

                val endCal = (startCal.clone() as Calendar).apply {
                    add(Calendar.MONTH, 1)
                    set(Calendar.DAY_OF_MONTH, 1)
                }

                val startDay = startCal.get(Calendar.DAY_OF_MONTH)
                val startMonthStr = MONTH_MAP[startCal.get(Calendar.MONTH)] ?: "Jan"
                val startYear = startCal.get(Calendar.YEAR)

                val endDay = 1
                val endMonthStr = MONTH_MAP[endCal.get(Calendar.MONTH)] ?: "Jan"
                val endYear = endCal.get(Calendar.YEAR)

                val startDateFmt = "${getOrdinal(startDay)} $startMonthStr $startYear"
                val endDateFmt = "${getOrdinal(endDay)} $endMonthStr $endYear"
                val periodDisplay = "$startDateFmt to $endDateFmt (Prorated)"

                val proratedRent = ((renter.monthlyRent / daysInMonth) * occupiedDays).roundToInt().toDouble()

                return BillingPeriodResult(
                    startDateFormatted = startDateFmt,
                    endDateFormatted = endDateFmt,
                    periodDisplay = periodDisplay,
                    isProrated = true,
                    totalDaysInMonth = daysInMonth,
                    occupiedDays = occupiedDays,
                    calculatedRent = proratedRent,
                    cycleLabel = "Option A (Prorated First Month)"
                )
            } else {
                // Standard 1st to 1st cycle
                val startCal = Calendar.getInstance().apply {
                    set(Calendar.YEAR, targetYear)
                    set(Calendar.MONTH, targetMonth)
                    set(Calendar.DAY_OF_MONTH, 1)
                }

                val endCal = (startCal.clone() as Calendar).apply {
                    add(Calendar.MONTH, 1)
                    set(Calendar.DAY_OF_MONTH, 1)
                }

                val startMonthStr = MONTH_MAP[startCal.get(Calendar.MONTH)] ?: "Jan"
                val startYear = startCal.get(Calendar.YEAR)

                val endMonthStr = MONTH_MAP[endCal.get(Calendar.MONTH)] ?: "Jan"
                val endYear = endCal.get(Calendar.YEAR)

                val startDateFmt = "1st $startMonthStr $startYear"
                val endDateFmt = "1st $endMonthStr $endYear"
                val periodDisplay = "$startDateFmt to $endDateFmt"

                return BillingPeriodResult(
                    startDateFormatted = startDateFmt,
                    endDateFormatted = endDateFmt,
                    periodDisplay = periodDisplay,
                    isProrated = false,
                    totalDaysInMonth = startCal.getActualMaximum(Calendar.DAY_OF_MONTH),
                    occupiedDays = startCal.getActualMaximum(Calendar.DAY_OF_MONTH),
                    calculatedRent = renter.monthlyRent,
                    cycleLabel = "Option A (1st of Month)"
                )
            }
        }
    }

    fun parseMonthYear(monthYearStr: String): Calendar? {
        val formats = listOf("MMMM yyyy", "MMM yyyy", "yyyy-MM", "MM/yyyy")
        for (fmt in formats) {
            try {
                val sdf = SimpleDateFormat(fmt, Locale.ENGLISH)
                val date = sdf.parse(monthYearStr.trim())
                if (date != null) {
                    return Calendar.getInstance().apply { time = date }
                }
            } catch (_: Exception) {}
        }
        return null
    }

    /**
     * Calculates the effective timestamp for a bill based on its billing cycle/month.
     */
    fun getBillEffectiveTimestamp(bill: BillEntity, renter: RenterEntity): Long {
        val parsedCal = parseMonthYear(bill.billMonthYear)
        if (parsedCal != null) {
            val moveInCal = parseDate(renter.moveInDate)
            val moveInDay = if (renter.rentCycleType == "MOVE_IN_DATE") {
                moveInCal.get(Calendar.DAY_OF_MONTH)
            } else {
                1
            }
            val maxDays = parsedCal.getActualMaximum(Calendar.DAY_OF_MONTH)
            parsedCal.set(Calendar.DAY_OF_MONTH, moveInDay.coerceAtMost(maxDays))
            parsedCal.set(Calendar.HOUR_OF_DAY, 0)
            parsedCal.set(Calendar.MINUTE, 0)
            parsedCal.set(Calendar.SECOND, 0)
            parsedCal.set(Calendar.MILLISECOND, 0)
            return parsedCal.timeInMillis
        }
        return bill.createdDate
    }

    /**
     * Determines the next bill month/year string (e.g. "September 2026") for a renter.
     * If the renter has previous bills, it picks the month following the latest bill.
     * If the renter has no previous bills, it uses the renter's move-in month/year.
     */
    fun getNextBillMonthYear(renter: RenterEntity?, bills: List<BillEntity>): String {
        val monthYearFormat = SimpleDateFormat("MMMM yyyy", Locale.ENGLISH)
        if (renter == null) return monthYearFormat.format(Date())

        val renterBills = bills.filter { it.renterId == renter.id }
        if (renterBills.isNotEmpty()) {
            val latestBillCal = renterBills.mapNotNull { bill ->
                val parsed = parseMonthYear(bill.billMonthYear)
                if (parsed != null) Pair(bill, parsed) else null
            }.maxByOrNull { it.second.timeInMillis }?.second

            if (latestBillCal != null) {
                val nextCal = latestBillCal.clone() as Calendar
                nextCal.add(Calendar.MONTH, 1)
                return monthYearFormat.format(nextCal.time)
            }
        }

        // If no previous bill exists, use move-in month/year
        val moveInCal = parseDate(renter.moveInDate)
        return monthYearFormat.format(moveInCal.time)
    }

    /**
     * Checks if the renter has completed a full month cycle (e.g. 1 month elapsed since move-in
     * or cycle date arrived for the current period).
     */
    fun isMonthCycleCompleted(renter: RenterEntity, bills: List<BillEntity>): Boolean {
        if (renter.status != "ACTIVE") return false
        val now = Calendar.getInstance()
        val currentYear = now.get(Calendar.YEAR)
        val currentMonth = now.get(Calendar.MONTH)
        val currentDay = now.get(Calendar.DAY_OF_MONTH)

        val moveInCal = parseDate(renter.moveInDate)
        val moveInYear = moveInCal.get(Calendar.YEAR)
        val moveInMonth = moveInCal.get(Calendar.MONTH)
        val moveInDay = moveInCal.get(Calendar.DAY_OF_MONTH)

        if (moveInCal.after(now)) return false

        val monthsDiff = (currentYear - moveInYear) * 12 + (currentMonth - moveInMonth)

        if (renter.rentCycleType == "MOVE_IN_DATE") {
            if (monthsDiff > 1) return true
            if (monthsDiff == 1 && currentDay >= moveInDay) return true
            return false
        } else {
            // Option A: 1st of every month
            if (monthsDiff >= 1) return true
            return false
        }
    }
}
