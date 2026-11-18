package com.example.notifications

import android.content.Context
import android.content.SharedPreferences
import com.example.data.model.BillEntity
import com.example.data.model.MeterSubmissionItem
import com.example.data.model.RenterEntity
import org.json.JSONArray
import org.json.JSONObject

data class CachedRenterDueSummary(
    val pendingAmount: Double,
    val unpaidCount: Int,
    val ownerName: String,
    val oldestUnpaidCreatedDate: Long = 0L,
    val oldestUnpaidMonthYear: String = ""
)

data class CachedRenterPortalSnapshot(
    val ownerName: String = "",
    val renterId: Int = 0,
    val roomNumber: String = "",
    val moveInDate: String = "",
    val rentCycleType: String = "MONTH_1ST",
    val monthlyRent: Double = 0.0,
    val renterStatus: String = "ACTIVE",
    val hasPendingMeterSubmission: Boolean = false,
    val bills: List<BillEntity> = emptyList()
)

/**
 * Persists notification baseline flags and deduplication keys across process restarts
 * and WorkManager runs so events are never missed and never duplicated.
 */
class NotificationStateStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val lock = Any()

    fun isBaselineSeeded(streamKey: String): Boolean = synchronized(lock) {
        prefs.getBoolean("$PREFIX_BASELINE$streamKey", false)
    }

    fun markBaselineSeeded(streamKey: String) = synchronized(lock) {
        prefs.edit().putBoolean("$PREFIX_BASELINE$streamKey", true).apply()
    }

    private fun readOrderedSeenEventsLocked(): MutableList<String> {
        val raw = prefs.getString(KEY_SEEN_EVENTS_ORDERED, null)
        if (raw != null) {
            return try {
                val arr = JSONArray(raw)
                val list = ArrayList<String>(arr.length())
                for (i in 0 until arr.length()) {
                    val value = arr.optString(i, "")
                    if (value.isNotEmpty()) list.add(value)
                }
                list
            } catch (_: Exception) {
                mutableListOf()
            }
        }
        // Migrate legacy StringSet seamlessly if present
        val legacy = prefs.getStringSet(KEY_SEEN_EVENTS, emptySet()) ?: emptySet()
        return legacy.toMutableList()
    }

    private fun writeOrderedSeenEventsLocked(events: List<String>) {
        val trimmed = if (events.size > MAX_SEEN_EVENTS) {
            events.subList(events.size - MAX_SEEN_EVENTS, events.size)
        } else {
            events
        }
        val arr = JSONArray()
        for (key in trimmed) {
            arr.put(key)
        }
        prefs.edit()
            .putString(KEY_SEEN_EVENTS_ORDERED, arr.toString())
            .remove(KEY_SEEN_EVENTS)
            .apply()
    }

    fun hasSeenEvent(eventKey: String): Boolean = synchronized(lock) {
        readOrderedSeenEventsLocked().contains(eventKey)
    }

    /**
     * Atomically marks [eventKey] as seen and returns true if it had NOT been seen before.
     */
    fun markEventSeenIfNew(eventKey: String): Boolean = synchronized(lock) {
        val current = readOrderedSeenEventsLocked()
        if (current.contains(eventKey)) {
            return@synchronized false
        }
        current.add(eventKey)
        writeOrderedSeenEventsLocked(current)
        true
    }

    fun markEventsSeenBatch(eventKeys: Collection<String>) = synchronized(lock) {
        if (eventKeys.isEmpty()) return@synchronized
        val current = readOrderedSeenEventsLocked()
        val seenSet = current.toHashSet()
        var changed = false
        for (key in eventKeys) {
            if (seenSet.add(key)) {
                current.add(key)
                changed = true
            }
        }
        if (changed) {
            writeOrderedSeenEventsLocked(current)
        }
    }

    fun getLastSeenKycTimestamp(ownerUid: String, renterId: Int): Long = synchronized(lock) {
        prefs.getLong("$PREFIX_KYC${ownerUid}_$renterId", 0L)
    }

    fun setLastSeenKycTimestamp(ownerUid: String, renterId: Int, timestamp: Long) = synchronized(lock) {
        prefs.edit().putLong("$PREFIX_KYC${ownerUid}_$renterId", timestamp).apply()
    }

    fun getLastSeenMeterStatus(renterUid: String, submissionId: String): String = synchronized(lock) {
        prefs.getString("$PREFIX_METER_STATUS${renterUid}_$submissionId", "") ?: ""
    }

    fun setLastSeenMeterStatus(renterUid: String, submissionId: String, status: String) = synchronized(lock) {
        prefs.edit().putString("$PREFIX_METER_STATUS${renterUid}_$submissionId", status).apply()
    }

    fun getLastSeenJoinStatus(renterUid: String, requestId: String): String = synchronized(lock) {
        prefs.getString("$PREFIX_JOIN_STATUS${renterUid}_$requestId", "") ?: ""
    }

    fun setLastSeenJoinStatus(renterUid: String, requestId: String, status: String) = synchronized(lock) {
        prefs.edit().putString("$PREFIX_JOIN_STATUS${renterUid}_$requestId", status).apply()
    }

    fun getLastSeenLinkKey(renterUid: String): String = synchronized(lock) {
        prefs.getString("$PREFIX_LINK_KEY$renterUid", "") ?: ""
    }

    fun setLastSeenLinkKey(renterUid: String, linkKey: String) = synchronized(lock) {
        prefs.edit().putString("$PREFIX_LINK_KEY$renterUid", linkKey).apply()
    }

    fun getLastDailyReminderDate(scopeKey: String): String = synchronized(lock) {
        prefs.getString("$PREFIX_DAILY_REMINDER$scopeKey", "") ?: ""
    }

    fun setLastDailyReminderDate(scopeKey: String, dateKey: String) = synchronized(lock) {
        prefs.edit().putString("$PREFIX_DAILY_REMINDER$scopeKey", dateKey).apply()
    }

    fun saveRenterDueCache(
        renterUid: String,
        pendingAmount: Double,
        unpaidCount: Int,
        ownerName: String,
        oldestUnpaidCreatedDate: Long = 0L,
        oldestUnpaidMonthYear: String = ""
    ) = synchronized(lock) {
        prefs.edit()
            .putLong("$PREFIX_RENTER_DUE_AMT$renterUid", java.lang.Double.doubleToRawLongBits(pendingAmount))
            .putInt("$PREFIX_RENTER_DUE_CNT$renterUid", unpaidCount)
            .putString("$PREFIX_RENTER_DUE_OWNER$renterUid", ownerName)
            .putLong("$PREFIX_RENTER_DUE_OLDEST_TS$renterUid", oldestUnpaidCreatedDate)
            .putString("$PREFIX_RENTER_DUE_OLDEST_MONTH$renterUid", oldestUnpaidMonthYear)
            .apply()
    }

    fun getRenterDueCache(renterUid: String): CachedRenterDueSummary = synchronized(lock) {
        val rawAmt = prefs.getLong("$PREFIX_RENTER_DUE_AMT$renterUid", java.lang.Double.doubleToRawLongBits(0.0))
        val amt = java.lang.Double.longBitsToDouble(rawAmt)
        val count = prefs.getInt("$PREFIX_RENTER_DUE_CNT$renterUid", 0)
        val owner = prefs.getString("$PREFIX_RENTER_DUE_OWNER$renterUid", "") ?: ""
        val oldestTs = prefs.getLong("$PREFIX_RENTER_DUE_OLDEST_TS$renterUid", 0L)
        val oldestMonth = prefs.getString("$PREFIX_RENTER_DUE_OLDEST_MONTH$renterUid", "") ?: ""
        CachedRenterDueSummary(
            pendingAmount = if (amt.isNaN()) 0.0 else amt,
            unpaidCount = count,
            ownerName = owner,
            oldestUnpaidCreatedDate = oldestTs,
            oldestUnpaidMonthYear = oldestMonth
        )
    }

    fun saveRenterPortalSnapshot(
        renterUid: String,
        ownerName: String,
        renter: RenterEntity?,
        bills: List<BillEntity>,
        submissions: List<MeterSubmissionItem>
    ) = synchronized(lock) {
        if (renterUid.isBlank()) return@synchronized
        val existing = getRenterPortalSnapshot(renterUid)
        val hasPendingSub = submissions.any { it.status.equals("PENDING", ignoreCase = true) }

        val obj = JSONObject().apply {
            put("ownerName", ownerName.ifBlank { existing?.ownerName.orEmpty() })
            put("renterId", renter?.id ?: existing?.renterId ?: 0)
            put("roomNumber", renter?.roomNumber ?: existing?.roomNumber.orEmpty())
            put("moveInDate", renter?.moveInDate ?: existing?.moveInDate.orEmpty())
            put("rentCycleType", renter?.rentCycleType ?: existing?.rentCycleType ?: "MONTH_1ST")
            put("monthlyRent", renter?.monthlyRent ?: existing?.monthlyRent ?: 0.0)
            put("renterStatus", renter?.status ?: existing?.renterStatus ?: "ACTIVE")
            put("hasPendingMeterSubmission", hasPendingSub)

            val billsArray = JSONArray()
            for (b in bills) {
                billsArray.put(JSONObject().apply {
                    put("id", b.id)
                    put("renterId", b.renterId)
                    put("billMonthYear", b.billMonthYear)
                    put("rentAmount", b.rentAmount)
                    put("totalBillAmount", b.totalBillAmount)
                    put("paidAmount", b.paidAmount)
                    put("status", b.status)
                    put("createdDate", b.createdDate)
                    put("billType", b.billType)
                })
            }
            put("bills", billsArray)
        }
        prefs.edit().putString("$PREFIX_RENTER_SNAPSHOT$renterUid", obj.toString()).apply()
    }

    fun getRenterPortalSnapshot(renterUid: String): CachedRenterPortalSnapshot? = synchronized(lock) {
        val raw = prefs.getString("$PREFIX_RENTER_SNAPSHOT$renterUid", null) ?: return@synchronized null
        return@synchronized try {
            val obj = JSONObject(raw)
            val billsArr = obj.optJSONArray("bills") ?: JSONArray()
            val parsedBills = mutableListOf<BillEntity>()
            val rId = obj.optInt("renterId", 0)
            val room = obj.optString("roomNumber", "")
            for (i in 0 until billsArr.length()) {
                val bObj = billsArr.optJSONObject(i) ?: continue
                parsedBills.add(
                    BillEntity(
                        id = bObj.optInt("id", 0),
                        renterId = bObj.optInt("renterId", rId),
                        renterName = "",
                        roomNumber = room,
                        billMonthYear = bObj.optString("billMonthYear", ""),
                        rentAmount = bObj.optDouble("rentAmount", 0.0),
                        totalBillAmount = bObj.optDouble("totalBillAmount", 0.0),
                        paidAmount = bObj.optDouble("paidAmount", 0.0),
                        status = bObj.optString("status", "UNPAID"),
                        createdDate = bObj.optLong("createdDate", 0L),
                        billType = bObj.optString("billType", "COMBINED")
                    )
                )
            }
            CachedRenterPortalSnapshot(
                ownerName = obj.optString("ownerName", ""),
                renterId = rId,
                roomNumber = room,
                moveInDate = obj.optString("moveInDate", ""),
                rentCycleType = obj.optString("rentCycleType", "MONTH_1ST"),
                monthlyRent = obj.optDouble("monthlyRent", 0.0),
                renterStatus = obj.optString("renterStatus", "ACTIVE"),
                hasPendingMeterSubmission = obj.optBoolean("hasPendingMeterSubmission", false),
                bills = parsedBills
            )
        } catch (_: Exception) {
            null
        }
    }

    fun saveOwnerPendingMeterRenterIds(ownerUid: String, renterIds: Set<Int>) = synchronized(lock) {
        if (ownerUid.isBlank()) return@synchronized
        val arr = JSONArray()
        for (id in renterIds) {
            arr.put(id)
        }
        prefs.edit().putString("$PREFIX_OWNER_PENDING_METER$ownerUid", arr.toString()).apply()
    }

    fun getOwnerPendingMeterRenterIds(ownerUid: String): Set<Int>? = synchronized(lock) {
        if (ownerUid.isBlank()) return@synchronized null
        val raw = prefs.getString("$PREFIX_OWNER_PENDING_METER$ownerUid", null) ?: return@synchronized null
        return@synchronized try {
            val arr = JSONArray(raw)
            val result = mutableSetOf<Int>()
            for (i in 0 until arr.length()) {
                val id = arr.optInt(i, 0)
                if (id > 0) result.add(id)
            }
            result
        } catch (_: Exception) {
            null
        }
    }

    fun clearAll() = synchronized(lock) {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val PREFS_NAME = "room_rent_notif_state"
        private const val KEY_SEEN_EVENTS = "seen_event_ids"
        private const val KEY_SEEN_EVENTS_ORDERED = "seen_event_ids_ordered"
        private const val MAX_SEEN_EVENTS = 5000

        private const val PREFIX_BASELINE = "baseline_"
        private const val PREFIX_KYC = "kyc_ts_"
        private const val PREFIX_METER_STATUS = "meter_status_"
        private const val PREFIX_JOIN_STATUS = "join_status_"
        private const val PREFIX_LINK_KEY = "link_key_"
        private const val PREFIX_DAILY_REMINDER = "daily_date_"
        private const val PREFIX_OWNER_PENDING_METER = "owner_pending_meter_"
        private const val PREFIX_RENTER_DUE_AMT = "renter_due_amt_"
        private const val PREFIX_RENTER_DUE_CNT = "renter_due_cnt_"
        private const val PREFIX_RENTER_DUE_OWNER = "renter_due_owner_"
        private const val PREFIX_RENTER_DUE_OLDEST_TS = "renter_due_oldest_ts_"
        private const val PREFIX_RENTER_DUE_OLDEST_MONTH = "renter_due_oldest_month_"
        private const val PREFIX_RENTER_SNAPSHOT = "renter_snapshot_"
    }
}
