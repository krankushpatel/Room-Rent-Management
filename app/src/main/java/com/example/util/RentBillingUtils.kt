package com.example.util

import com.example.data.model.BillEntity
import com.example.data.model.MeterSubmissionItem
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
    val cycleLabel: String,         // "Option A (1st of Month)" or "Option B (Custom Move-in Date)"
    val endCalMillis: Long = 0L     // Exact timestamp (at start of end date) when this period completes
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

    private val HINDI_MONTH_REPLACEMENTS = listOf(
        "जनवरी" to "Jan",
        "फ़रवरी" to "Feb",
        "फरवरी" to "Feb",
        "मार्च" to "Mar",
        "अप्रैल" to "Apr",
        "मई" to "May",
        "जून" to "Jun",
        "जुलाई" to "Jul",
        "अगस्त" to "Aug",
        "सितंबर" to "Sep",
        "सितम्बर" to "Sep",
        "अक्टूबर" to "Oct",
        "अक्तूबर" to "Oct",
        "नवंबर" to "Nov",
        "नवम्बर" to "Nov",
        "दिसंबर" to "Dec",
        "दिसम्बर" to "Dec"
    )

    private fun normalizeLocalizedDateText(raw: String): String {
        var normalized = raw.trim()
        // Convert Devanagari digits (०-९) to ASCII digits (0-9)
        val sb = StringBuilder(normalized.length)
        for (ch in normalized) {
            if (ch in '०'..'९') {
                sb.append(('0'.code + (ch.code - '०'.code)).toChar())
            } else {
                sb.append(ch)
            }
        }
        normalized = sb.toString()
        for ((hiMonth, enMonth) in HINDI_MONTH_REPLACEMENTS) {
            if (normalized.contains(hiMonth)) {
                normalized = normalized.replace(hiMonth, enMonth)
            }
        }
        return normalized
    }

    /**
     * Parse moveInDate string into Calendar object, or null if blank / invalid.
     * Supports: "15 Aug 2026", "15 August 2026", "2026-08-15", "15/08/2026", "15-08-2026", plus legacy Hindi month names.
     */
    fun parseDate(dateStr: String): Calendar? {
        if (dateStr.isBlank()) return null

        val trimmed = dateStr.trim()
        val normalized = normalizeLocalizedDateText(trimmed)
        val candidates = if (normalized != trimmed) listOf(trimmed, normalized) else listOf(trimmed)

        val formats = listOf(
            "dd MMM yyyy", "d MMM yyyy",
            "dd MMMM yyyy", "d MMMM yyyy",
            "yyyy-MM-dd",
            "dd/MM/yyyy", "d/M/yyyy",
            "dd-MM-yyyy", "d-M-yyyy"
        )
        val locales = listOf(Locale.ENGLISH, Locale("hi", "IN"))

        for (candidate in candidates) {
            for (locale in locales) {
                for (fmt in formats) {
                    try {
                        val sdf = SimpleDateFormat(fmt, locale)
                        sdf.isLenient = false
                        val date = sdf.parse(candidate)
                        if (date != null) {
                            return Calendar.getInstance().apply { time = date }
                        }
                    } catch (_: Exception) {}
                }
            }
        }
        return null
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
        val moveInDay = moveInCal?.get(Calendar.DAY_OF_MONTH) ?: 1
        val moveInMonth = moveInCal?.get(Calendar.MONTH) ?: -1 // 0-indexed, -1 if unparseable
        val moveInYear = moveInCal?.get(Calendar.YEAR) ?: -1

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
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }

            val endCal = (startCal.clone() as Calendar).apply {
                add(Calendar.MONTH, 1)
                val maxDays = getActualMaximum(Calendar.DAY_OF_MONTH)
                set(Calendar.DAY_OF_MONTH, moveInDay.coerceAtMost(maxDays))
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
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
                cycleLabel = "Option B (Anniversary Cycle)",
                endCalMillis = endCal.timeInMillis
            )
        } else {
            // ========================================================
            // OPTION A: 1st of Every Month
            // ========================================================
            val isFirstMoveInMonth = (moveInCal != null && targetYear == moveInYear && targetMonth == moveInMonth)

            if (isFirstMoveInMonth && moveInDay > 1) {
                // Mid-month move-in prorated bill covering move-in date to 1st of next month
                val startCal = (moveInCal!!.clone() as Calendar).apply {
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                val daysInMonth = startCal.getActualMaximum(Calendar.DAY_OF_MONTH)
                val occupiedDays = (daysInMonth - moveInDay + 1).coerceAtLeast(1)

                val endCal = (startCal.clone() as Calendar).apply {
                    add(Calendar.MONTH, 1)
                    set(Calendar.DAY_OF_MONTH, 1)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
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
                    cycleLabel = "Option A (Prorated First Month)",
                    endCalMillis = endCal.timeInMillis
                )
            } else {
                // Standard 1st to 1st cycle
                val startCal = Calendar.getInstance().apply {
                    set(Calendar.YEAR, targetYear)
                    set(Calendar.MONTH, targetMonth)
                    set(Calendar.DAY_OF_MONTH, 1)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }

                val endCal = (startCal.clone() as Calendar).apply {
                    add(Calendar.MONTH, 1)
                    set(Calendar.DAY_OF_MONTH, 1)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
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
                    cycleLabel = "Option A (1st of Month)",
                    endCalMillis = endCal.timeInMillis
                )
            }
        }
    }

    fun parseMonthYear(monthYearStr: String): Calendar? {
        if (monthYearStr.isBlank()) return null
        val trimmed = monthYearStr.trim()
        val normalized = normalizeLocalizedDateText(trimmed)
        val candidates = if (normalized != trimmed) listOf(trimmed, normalized) else listOf(trimmed)
        val formats = listOf("MMMM yyyy", "MMM yyyy", "yyyy-MM", "MM/yyyy")
        val locales = listOf(Locale.ENGLISH, Locale("hi", "IN"))
        for (candidate in candidates) {
            for (locale in locales) {
                for (fmt in formats) {
                    try {
                        val sdf = SimpleDateFormat(fmt, locale)
                        sdf.isLenient = false
                        val date = sdf.parse(candidate)
                        if (date != null) {
                            return Calendar.getInstance().apply { time = date }
                        }
                    } catch (_: Exception) {}
                }
            }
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
            val moveInDay = if (renter.rentCycleType == "MOVE_IN_DATE" && moveInCal != null) {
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

    fun getLatestMeterReading(renter: RenterEntity?, bills: List<BillEntity>): Double {
        val scopedBills = if (renter != null && renter.id > 0) {
            val matched = bills.filter { it.renterId == renter.id }
            matched.ifEmpty { bills }
        } else {
            bills
        }
        val latestBillReading = scopedBills
            .filter { it.currentElectricityMeter > 0 }
            .maxWithOrNull(
                compareBy<BillEntity> { parseMonthYear(it.billMonthYear)?.timeInMillis ?: it.createdDate }
                    .thenBy { it.createdDate }
                    .thenBy { it.id }
            )?.currentElectricityMeter
        return maxOf(renter?.initialElectricityMeter ?: 0.0, latestBillReading ?: 0.0)
    }

    fun hasRentBillForMonth(
        renter: RenterEntity?,
        bills: List<BillEntity>,
        billMonthYear: String
    ): Boolean {
        if (billMonthYear.isBlank()) return false
        val target = billMonthYear.trim()
        return bills.any { bill ->
            val renterMatches = renter == null || renter.id <= 0 || bill.renterId == renter.id
            renterMatches &&
                bill.billType != "UTILITY_ONLY" &&
                bill.rentAmount > 0 &&
                bill.billMonthYear.trim().equals(target, ignoreCase = true)
        }
    }

    fun getRecommendedBillTypeForMonth(
        renter: RenterEntity?,
        bills: List<BillEntity>,
        billMonthYear: String
    ): String {
        return if (hasRentBillForMonth(renter, bills, billMonthYear)) {
            "UTILITY_ONLY"
        } else {
            "COMBINED"
        }
    }

    /**
     * Returns the most recent REJECTED meter submission whose month has not yet been
     * subsequently approved or billed after that rejection.
     */
    fun getEffectiveRejectedSubmission(
        bills: List<BillEntity>,
        submissions: List<MeterSubmissionItem>
    ): MeterSubmissionItem? {
        val sortedSubs = submissions.sortedByDescending { it.createdAt }
        for (sub in sortedSubs) {
            if (!sub.status.equals("REJECTED", ignoreCase = true)) continue
            val targetMonth = sub.billMonthYear.trim()
            if (targetMonth.isBlank()) continue

            val approvedLaterForMonth = sortedSubs.any { other ->
                other.billMonthYear.trim().equals(targetMonth, ignoreCase = true) &&
                    other.createdAt >= sub.createdAt &&
                    other.status.equals("APPROVED", ignoreCase = true)
            }
            val billedLaterForMonth = bills.any { bill ->
                bill.billMonthYear.trim().equals(targetMonth, ignoreCase = true) &&
                    bill.createdDate >= sub.createdAt
            }
            if (!approvedLaterForMonth && !billedLaterForMonth) {
                return sub
            }
        }
        return null
    }

    /**
     * Determines the smart default month for renter meter submission:
     * 1) If an owner rejected a bill/submission for a month (and it wasn't later approved/billed), stay on that SAME month.
     * 2) Otherwise use the next 1-month cycle after the latest bill, or current month/move-in window.
     */
    fun getSmartMeterSubmissionMonth(
        renter: RenterEntity?,
        bills: List<BillEntity>,
        submissions: List<MeterSubmissionItem>,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val rejected = getEffectiveRejectedSubmission(bills, submissions)
        if (rejected != null && rejected.billMonthYear.isNotBlank()) {
            return rejected.billMonthYear.trim()
        }
        return getNextBillMonthYear(renter, bills, nowMillis)
    }

    fun getSelectableMonthYears(
        extraMonths: List<String> = emptyList(),
        nowMillis: Long = System.currentTimeMillis()
    ): List<String> {
        val fmt = SimpleDateFormat("MMMM yyyy", Locale.ENGLISH)
        val map = LinkedHashMap<String, Long>()

        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.MONTH, -6)
        }
        repeat(9) {
            val label = fmt.format(cal.time)
            map[label.lowercase(Locale.ENGLISH)] = cal.timeInMillis
            cal.add(Calendar.MONTH, 1)
        }

        for (raw in extraMonths) {
            val trimmed = raw.trim()
            if (trimmed.isBlank()) continue
            val parsed = parseMonthYear(trimmed)
            if (parsed != null) {
                parsed.set(Calendar.DAY_OF_MONTH, 1)
                parsed.set(Calendar.HOUR_OF_DAY, 0)
                parsed.set(Calendar.MINUTE, 0)
                parsed.set(Calendar.SECOND, 0)
                parsed.set(Calendar.MILLISECOND, 0)
                val normalized = fmt.format(parsed.time)
                map[normalized.lowercase(Locale.ENGLISH)] = parsed.timeInMillis
            }
        }

        return map.entries
            .sortedBy { it.value }
            .map { entry ->
                val c = Calendar.getInstance().apply { timeInMillis = entry.value }
                fmt.format(c.time)
            }
    }

    /**
     * Determines the next bill month/year string (e.g. "September 2026") for a renter.
     * Only considers bills containing room rent (ignores standalone utility-only bills).
     * If the renter has previous bills, it picks the month following the latest rent bill.
     * If the renter has no previous bills, uses move-in month (if within 2 months) else current month.
     */
    fun getNextBillMonthYear(
        renter: RenterEntity?,
        bills: List<BillEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val monthYearFormat = SimpleDateFormat("MMMM yyyy", Locale.ENGLISH)
        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        if (renter == null) return monthYearFormat.format(nowCal.time)

        val renterRentBills = bills.filter {
            (renter.id <= 0 || it.renterId == renter.id) &&
                it.billType != "UTILITY_ONLY" &&
                it.rentAmount > 0
        }
        if (renterRentBills.isNotEmpty()) {
            val latestBillCal = renterRentBills.mapNotNull { bill ->
                val parsed = parseMonthYear(bill.billMonthYear)
                if (parsed != null) Pair(bill, parsed) else null
            }.maxByOrNull { it.second.timeInMillis }?.second

            if (latestBillCal != null) {
                val nextCal = latestBillCal.clone() as Calendar
                nextCal.add(Calendar.MONTH, 1)
                return monthYearFormat.format(nextCal.time)
            }
        }

        // If no previous bill exists: use move-in month/year if within 2 months of current date;
        // otherwise default to current month so long-standing tenants start at the current cycle.
        if (renter.moveInDate.isBlank()) {
            return monthYearFormat.format(nowCal.time)
        }
        val moveInCal = parseDate(renter.moveInDate) ?: return monthYearFormat.format(nowCal.time)
        val monthDiff = (nowCal.get(Calendar.YEAR) - moveInCal.get(Calendar.YEAR)) * 12 +
            (nowCal.get(Calendar.MONTH) - moveInCal.get(Calendar.MONTH))
        return if (monthDiff in -1..2) {
            monthYearFormat.format(moveInCal.time)
        } else {
            monthYearFormat.format(nowCal.time)
        }
    }

    /**
     * Computes separate rent due and utility due for a renter from their unpaid bills.
     * Room rent has strict priority: Payments first clear Room Rent completely,
     * and any remaining unpaid balance goes towards electricity/utility dues.
     */
    fun getRenterDueBreakdown(renter: RenterEntity, bills: List<BillEntity>): DueBreakdown {
        val actualTotalDue = renter.currentDueBalance.coerceAtLeast(0.0)
        if (actualTotalDue <= 0.0) {
            return DueBreakdown(rentDue = 0.0, utilityDue = 0.0, totalDue = 0.0)
        }

        val renterUnpaidBills = bills.filter { it.renterId == renter.id && it.status != "PAID" }.sortedBy { it.id }
        if (renterUnpaidBills.isEmpty()) {
            return DueBreakdown(rentDue = actualTotalDue, utilityDue = 0.0, totalDue = actualTotalDue)
        }

        var rawRentDue = 0.0
        var rawUtilityDue = 0.0

        for (bill in renterUnpaidBills) {
            val unpaid = (bill.totalBillAmount - bill.paidAmount).coerceAtLeast(0.0)
            if (unpaid > 0) {
                when (bill.billType) {
                    "UTILITY_ONLY" -> rawUtilityDue += unpaid
                    "RENT_ONLY" -> rawRentDue += unpaid
                    else -> {
                        // COMBINED BILL: Room Rent has strict PRIORITY!
                        val rentTotal = bill.rentAmount
                        val utilityTotal = (bill.electricityCost + bill.waterCharge + bill.otherCharge).coerceAtLeast(0.0)
                        val effectivePaid = bill.paidAmount + bill.advanceAdjusted

                        // 1. Room rent is covered first by whatever was paid
                        val rentPaid = minOf(effectivePaid, rentTotal)
                        val rentUnpaid = (rentTotal - rentPaid).coerceAtLeast(0.0)

                        // 2. Remaining payment after covering room rent goes towards electricity/utility
                        val remainingPaymentForUtility = (effectivePaid - rentTotal).coerceAtLeast(0.0)
                        val utilityPaid = minOf(remainingPaymentForUtility, utilityTotal)
                        val utilityUnpaid = (utilityTotal - utilityPaid).coerceAtLeast(0.0)

                        rawRentDue += rentUnpaid
                        rawUtilityDue += utilityUnpaid
                    }
                }
            }
        }

        // Ensure Room Rent gets strict priority against actual total due balance
        val finalRentDue = minOf(rawRentDue, actualTotalDue)
        val finalUtilityDue = (actualTotalDue - finalRentDue).coerceAtLeast(0.0)

        return DueBreakdown(
            rentDue = finalRentDue,
            utilityDue = finalUtilityDue,
            totalDue = actualTotalDue
        )
    }

    /**
     * Checks if the renter has completed a full month cycle and a new bill is pending to be generated.
     * The cycle is ONLY marked completed when today's date has reached or passed the end date of that billing period.
     * If the cycle is currently ongoing (e.g. 2nd Oct to 2nd Nov and today is 9th Oct), it returns false.
     */
    fun isMonthCycleCompleted(
        renter: RenterEntity,
        bills: List<BillEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (renter.status != "ACTIVE") return false

        val todayCal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val parsedMoveIn = parseDate(renter.moveInDate) ?: return false
        val moveInCal = parsedMoveIn.apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (moveInCal.after(todayCal)) return false

        // Determine what the next unbilled cycle month/year is (e.g. "October 2026")
        val nextMonthYear = getNextBillMonthYear(renter, bills, nowMillis)

        // Calculate the exact billing period for this next cycle
        val periodResult = calculateBillingPeriod(renter, nextMonthYear)
        if (periodResult.endCalMillis <= 0L) return false

        // The month cycle is completed ONLY IF today is on or after the end date of that billing cycle!
        return todayCal.timeInMillis >= periodResult.endCalMillis
    }

    fun calendarDaysBetween(startMs: Long, endMs: Long): Int {
        if (startMs <= 0L || endMs <= startMs) return 0
        val startCal = Calendar.getInstance().apply {
            timeInMillis = startMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val endCal = Calendar.getInstance().apply {
            timeInMillis = endMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val diff = endCal.timeInMillis - startCal.timeInMillis
        if (diff <= 0L) return 0
        return java.util.concurrent.TimeUnit.MILLISECONDS.toDays(diff).toInt()
    }
}

data class DueBreakdown(
    val rentDue: Double,
    val utilityDue: Double,
    val totalDue: Double
)
