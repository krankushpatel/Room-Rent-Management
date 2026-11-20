package com.example.data

import com.example.data.dao.RentDao
import com.example.data.model.BillEntity
import com.example.data.model.ExpenseEntity
import com.example.data.model.PastRenterEntity
import com.example.data.model.PaymentLogEntity
import com.example.data.model.RenterEntity
import com.example.data.model.RoomEntity
import kotlinx.coroutines.flow.Flow
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.*

data class DeleteRenterResult(
    val pastRenter: PastRenterEntity,
    val updatedRoom: RoomEntity?
)

data class ReassignRoomResult(
    val updatedRenter: RenterEntity,
    val oldRoomUpdated: RoomEntity?,
    val newRoomUpdated: RoomEntity
)

class RentRepository(private val rentDao: RentDao) {

    private val idRandom = SecureRandom()

    private suspend fun allocateUniqueId(exists: suspend (Int) -> Boolean): Int {
        repeat(24) {
            val candidate = 100_000_000 + idRandom.nextInt(1_900_000_000)
            if (!exists(candidate)) return candidate
        }
        return ((System.currentTimeMillis() % 1_800_000_000L).toInt() + 100_000_000)
            .coerceAtLeast(100_000_000)
    }

    val allRooms: Flow<List<RoomEntity>> = rentDao.getAllRooms()
    val allRenters: Flow<List<RenterEntity>> = rentDao.getAllRenters()
    val allBills: Flow<List<BillEntity>> = rentDao.getAllBills()
    val allPayments: Flow<List<PaymentLogEntity>> = rentDao.getAllPayments()
    val allExpenses: Flow<List<ExpenseEntity>> = rentDao.getAllExpenses()
    val allPastRenters: Flow<List<PastRenterEntity>> = rentDao.getAllPastRenters()

    fun getBillsForRenter(renterId: Int): Flow<List<BillEntity>> = rentDao.getBillsForRenter(renterId)
    suspend fun getBillsForRenterList(renterId: Int): List<BillEntity> = rentDao.getBillsForRenterList(renterId)
    suspend fun getAllBillsList(): List<BillEntity> = rentDao.getAllBillsList()
    suspend fun getBillById(billId: Int): BillEntity? = rentDao.getBillById(billId)
    suspend fun getBillBySubmissionId(submissionId: String): BillEntity? = rentDao.getBillBySubmissionId(submissionId)
    suspend fun updateBill(bill: BillEntity) = rentDao.updateBill(bill)
    fun getPaymentsForRenter(renterId: Int): Flow<List<PaymentLogEntity>> = rentDao.getPaymentsForRenter(renterId)
    suspend fun getLatestPayment(): PaymentLogEntity? = rentDao.getLatestPayment()

    suspend fun getRenterById(renterId: Int): RenterEntity? = rentDao.getRenterById(renterId)
    suspend fun getRoomById(roomId: Int): RoomEntity? = rentDao.getRoomById(roomId)
    suspend fun getRoomByNumber(roomNumber: String): RoomEntity? = rentDao.getRoomByNumber(roomNumber)
    suspend fun insertRoom(room: RoomEntity): Long {
        val assigned = if (room.id <= 0) {
            room.copy(id = allocateUniqueId { rentDao.roomExists(it) })
        } else {
            room
        }
        return rentDao.insertRoom(assigned)
    }
    suspend fun updateRoom(room: RoomEntity) = rentDao.updateRoom(room)
    suspend fun deleteRoom(room: RoomEntity) = rentDao.deleteRoom(room)

    suspend fun addRenter(renter: RenterEntity): Long {
        val finalRenterId = if (renter.id <= 0) {
            allocateUniqueId { rentDao.renterExists(it) }
        } else {
            renter.id
        }
        val renterToInsert = renter.copy(id = finalRenterId)
        rentDao.insertRenter(renterToInsert)

        // If initial security was paid upon adding renter, log initial receipt
        if (renter.securityPaid > 0) {
            val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH)
            val dateStr = renter.securityPaidDate.ifBlank { dateFormat.format(Date()) }
            val secPayId = allocateUniqueId { rentDao.paymentExists(it) }
            val paymentLog = PaymentLogEntity(
                id = secPayId,
                renterId = finalRenterId,
                renterName = renter.fullName,
                roomNumber = renter.roomNumber,
                amountPaid = renter.securityPaid,
                paymentMode = "CASH",
                paymentDate = System.currentTimeMillis(),
                paymentDateFormatted = dateStr,
                billId = null,
                remarks = "Initial Advance / Security Deposit Received"
            )
            rentDao.insertPayment(paymentLog)
        }

        if (renter.roomNumber.isNotBlank() || renter.roomId != null) {
            val trimmedRoomNum = renter.roomNumber.trim()
            val room = (renter.roomId?.let { rentDao.getRoomById(it) })
                ?: rentDao.getRoomByNumber(trimmedRoomNum)
            if (room != null) {
                rentDao.updateRoom(room.copy(isOccupied = true))
                if (renter.roomId != room.id || renter.roomNumber != room.roomNumber) {
                    rentDao.updateRenter(
                        renterToInsert.copy(
                            roomId = room.id,
                            roomNumber = room.roomNumber
                        )
                    )
                }
            } else if (trimmedRoomNum.isNotEmpty()) {
                val newRoomId = insertRoom(
                    RoomEntity(
                        roomNumber = trimmedRoomNum,
                        isOccupied = true,
                        defaultMonthlyRent = renter.monthlyRent,
                        defaultWaterBill = renter.fixedWaterCharge,
                        electricityUnitRate = renter.electricityUnitRate
                    )
                )
                rentDao.updateRenter(
                    renterToInsert.copy(
                        roomId = newRoomId.toInt(),
                        roomNumber = trimmedRoomNum
                    )
                )
            }
        }
        return finalRenterId.toLong()
    }

    suspend fun updateRenter(renter: RenterEntity) = rentDao.updateRenter(renter)

    suspend fun deleteRenter(renter: RenterEntity): DeleteRenterResult {
        // Save to PastRenterEntity before purging
        val bills = rentDao.getBillsForRenterList(renter.id)
        val totalBillAmount = bills.sumOf { it.totalBillAmount }

        val addressParts = mutableListOf<String>()
        if (renter.villageStreet.isNotBlank()) addressParts.add("vill - ${renter.villageStreet}")
        if (renter.postOffice.isNotBlank()) addressParts.add("po - ${renter.postOffice}")
        if (renter.policeStation.isNotBlank()) addressParts.add("ps - ${renter.policeStation}")
        if (renter.district.isNotBlank()) addressParts.add("dist. - ${renter.district}")
        if (renter.stateName.isNotBlank()) addressParts.add("state - ${renter.stateName}")
        if (renter.pincode.isNotBlank()) addressParts.add("pincode - ${renter.pincode}")
        val formattedAddress = if (addressParts.isNotEmpty()) addressParts.joinToString(", ") else "Address not provided"

        val aadhar = if (!renter.familyAadharNumber.isNullOrBlank()) {
            renter.familyAadharNumber
        } else if (!renter.roommatesInfo.isNullOrBlank()) {
            renter.roommatesInfo.orEmpty()
        } else {
            "N/A"
        }

        val endDateStr = SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH).format(Date())
        val pastRenterId = allocateUniqueId { rentDao.pastRenterExists(it) }

        val pastRenter = PastRenterEntity(
            id = pastRenterId,
            roomNumber = renter.roomNumber,
            name = renter.fullName,
            mobileNumber = renter.mobileNumber,
            aadharNumber = aadhar,
            address = formattedAddress,
            startDate = if (renter.moveInDate.isNotBlank()) renter.moveInDate else "N/A",
            endDate = endDateStr,
            endedDateMs = System.currentTimeMillis(),
            totalRentIncludingElectricity = totalBillAmount
        )

        rentDao.insertPastRenter(pastRenter)

        rentDao.deleteRenter(renter)
        rentDao.deleteBillsForRenter(renter.id)
        rentDao.deletePaymentsForRenter(renter.id)
        var updatedRoomResult: RoomEntity? = null
        if (renter.roomNumber.isNotBlank()) {
            val room = rentDao.getRoomByNumber(renter.roomNumber)
            val remainingActiveRenters = rentDao.getAllRentersList()
                .filter { it.status == "ACTIVE" && it.id != renter.id && it.roomNumber.equals(renter.roomNumber, ignoreCase = true) }
            if (remainingActiveRenters.isEmpty()) {
                if (room != null) {
                    val updatedRoom = room.copy(isOccupied = false)
                    rentDao.updateRoom(updatedRoom)
                    updatedRoomResult = updatedRoom
                } else {
                    val newRoomId = allocateUniqueId { rentDao.roomExists(it) }
                    val newVacantRoom = RoomEntity(
                        id = newRoomId,
                        roomNumber = renter.roomNumber,
                        isOccupied = false,
                        defaultMonthlyRent = renter.monthlyRent,
                        defaultWaterBill = renter.fixedWaterCharge,
                        electricityUnitRate = renter.electricityUnitRate
                    )
                    rentDao.insertRoom(newVacantRoom)
                    updatedRoomResult = newVacantRoom
                }
            } else {
                updatedRoomResult = room
            }
        }
        return DeleteRenterResult(
            pastRenter = pastRenter,
            updatedRoom = updatedRoomResult
        )
    }

    suspend fun deletePastRenter(pastRenter: PastRenterEntity) {
        rentDao.deletePastRenter(pastRenter)
    }

    /**
     * Atomically shifts an active renter from their current room to a different target room,
     * preserving all billing history, payments, deposits, dues, and linked portal UID.
     */
    suspend fun reassignRenterRoom(
        renter: RenterEntity,
        targetRoom: RoomEntity,
        newMonthlyRent: Double,
        newFixedWaterCharge: Double,
        newElectricityUnitRate: Double,
        newInitialMeterReading: Double?
    ): ReassignRoomResult {
        val oldRoomNumber = renter.roomNumber.trim()
        val oldRoom = renter.roomId?.let { rentDao.getRoomById(it) }
            ?: if (oldRoomNumber.isNotBlank()) rentDao.getRoomByNumber(oldRoomNumber) else null

        val updatedRenter = renter.copy(
            roomId = targetRoom.id,
            roomNumber = targetRoom.roomNumber,
            monthlyRent = newMonthlyRent.coerceAtLeast(0.0),
            fixedWaterCharge = newFixedWaterCharge.coerceAtLeast(0.0),
            electricityUnitRate = newElectricityUnitRate.coerceAtLeast(0.0),
            initialElectricityMeter = newInitialMeterReading?.coerceAtLeast(0.0) ?: renter.initialElectricityMeter
        )
        rentDao.updateRenter(updatedRenter)

        val occupiedNewRoom = targetRoom.copy(isOccupied = true)
        rentDao.updateRoom(occupiedNewRoom)

        var updatedOldRoom: RoomEntity? = null
        if (oldRoom != null && oldRoom.id != targetRoom.id) {
            val remainingInOldRoom = rentDao.getAllRentersList().filter {
                it.status == "ACTIVE" &&
                    it.id != renter.id &&
                    (it.roomId == oldRoom.id || it.roomNumber.equals(oldRoom.roomNumber, ignoreCase = true))
            }
            if (remainingInOldRoom.isEmpty()) {
                val vacatedOld = oldRoom.copy(isOccupied = false)
                rentDao.updateRoom(vacatedOld)
                updatedOldRoom = vacatedOld
            } else {
                updatedOldRoom = oldRoom
            }
        }

        return ReassignRoomResult(
            updatedRenter = updatedRenter,
            oldRoomUpdated = updatedOldRoom,
            newRoomUpdated = occupiedNewRoom
        )
    }

    suspend fun settleDepositRefund(
        renterId: Int,
        refundAmount: Double,
        deductionAmount: Double,
        remarks: String
    ): PaymentLogEntity? {
        val renter = rentDao.getRenterById(renterId) ?: return null
        val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH)
        val dateStr = dateFormat.format(Date())
        val paymentId = allocateUniqueId { rentDao.paymentExists(it) }

        val paymentLog = PaymentLogEntity(
            id = paymentId,
            renterId = renter.id,
            renterName = renter.fullName,
            roomNumber = renter.roomNumber,
            amountPaid = refundAmount,
            paymentMode = "REFUND",
            paymentDate = System.currentTimeMillis(),
            paymentDateFormatted = dateStr,
            billId = null,
            remarks = "Security Deposit Refunded (Deduction: ₹${"%.0f".format(deductionAmount)}). $remarks".trim()
        )
        rentDao.insertPayment(paymentLog)

        rentDao.updateRenter(renter.copy(securityPaid = 0.0))
        return paymentLog
    }

    suspend fun recordPayment(
        renterId: Int,
        amount: Double,
        paymentMode: String,
        remarks: String,
        paymentDateMs: Long = System.currentTimeMillis(),
        paymentCategory: String = "RENT", // "ADVANCE" or "RENT"
        transactionRef: String = ""
    ): List<PaymentLogEntity> {
        val renter = rentDao.getRenterById(renterId) ?: return emptyList()
        val createdPayments = mutableListOf<PaymentLogEntity>()
        val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH)
        val dateStr = dateFormat.format(Date(paymentDateMs))

        val isSecurityCategory = paymentCategory.equals("ADVANCE", ignoreCase = true) ||
                paymentCategory.equals("SECURITY", ignoreCase = true) ||
                paymentCategory.equals("ADVANCE_SECURITY", ignoreCase = true)

        val pendingSecurity = (renter.totalSecurityAgreed - renter.securityPaid).coerceAtLeast(0.0)

        if (isSecurityCategory && pendingSecurity > 0.0) {
            // Security Deposit Allocation
            val secAllocation = minOf(amount, pendingSecurity)
            val surplus = amount - secAllocation
            val updatedSecurityPaid = renter.securityPaid + secAllocation
            val newPromiseDate = if (updatedSecurityPaid >= renter.totalSecurityAgreed) null else renter.securityPromiseDate

            val trimmedRemarks = remarks.trim()
            val defaultNote = when {
                trimmedRemarks.isBlank() -> "Advance / Security Deposit Received"
                trimmedRemarks.contains("Security", ignoreCase = true) ||
                    trimmedRemarks.contains("डिपॉजिट", ignoreCase = true) -> trimmedRemarks
                else -> "Security Deposit: $trimmedRemarks"
            }
            val secPayId = allocateUniqueId { rentDao.paymentExists(it) }
            val secPaymentLog = PaymentLogEntity(
                id = secPayId,
                renterId = renter.id,
                renterName = renter.fullName,
                roomNumber = renter.roomNumber,
                amountPaid = secAllocation,
                paymentMode = paymentMode,
                paymentDate = paymentDateMs,
                paymentDateFormatted = dateStr,
                billId = null,
                remarks = defaultNote,
                transactionRef = transactionRef.trim()
            )
            rentDao.insertPayment(secPaymentLog)
            createdPayments.add(secPaymentLog)

            val renterWithUpdatedSecurity = renter.copy(
                securityPaid = updatedSecurityPaid,
                securityPaidDate = dateStr,
                securityPromiseDate = newPromiseDate
            )
            rentDao.updateRenter(renterWithUpdatedSecurity)

            // If there's surplus after paying security, allocate surplus to bills / rent balance
            if (surplus > 0.0) {
                val surplusLog = allocateBillPayment(
                    renter = renterWithUpdatedSecurity,
                    amount = surplus,
                    paymentMode = paymentMode,
                    paymentDateMs = paymentDateMs,
                    dateStr = dateStr,
                    paymentCategory = "RENT",
                    remarks = "Surplus payment from advance (₹${"%,.0f".format(surplus)})",
                    transactionRef = transactionRef.trim()
                )
                createdPayments.add(surplusLog)
            }
        } else {
            // Rent / Utility / Advance Rent Payment
            val rentLog = allocateBillPayment(
                renter = renter,
                amount = amount,
                paymentMode = paymentMode,
                paymentDateMs = paymentDateMs,
                dateStr = dateStr,
                paymentCategory = paymentCategory,
                remarks = remarks,
                transactionRef = transactionRef.trim()
            )
            createdPayments.add(rentLog)
        }
        return createdPayments
    }

    private suspend fun allocateBillPayment(
        renter: RenterEntity,
        amount: Double,
        paymentMode: String,
        paymentDateMs: Long,
        dateStr: String,
        paymentCategory: String,
        remarks: String,
        transactionRef: String = ""
    ): PaymentLogEntity {
        val renterId = renter.id
        val rawUnpaidBills = rentDao.getUnpaidBillsForRenter(renterId)
        val unpaidBills = when (paymentCategory.uppercase(Locale.ROOT)) {
            "ELECTRICITY" -> rawUnpaidBills.sortedWith(
                compareByDescending<BillEntity> { it.billType == "UTILITY_ONLY" }
                    .thenByDescending { it.electricityCost > 0 }
                    .thenBy { it.id }
            )
            "RENT" -> rawUnpaidBills.sortedWith(
                compareByDescending<BillEntity> { it.billType == "RENT_ONLY" }
                    .thenByDescending { it.rentAmount > 0 }
                    .thenBy { it.id }
            )
            else -> rawUnpaidBills.sortedWith(
                compareByDescending<BillEntity> { it.billType == "RENT_ONLY" || it.rentAmount > 0 }
                    .thenBy { it.id }
            )
        }
        val targetBill = unpaidBills.firstOrNull() ?: rentDao.getBillsForRenterList(renterId).maxByOrNull { it.id }
        val targetBillId = targetBill?.id

        var unallocated = amount
        for (b in unpaidBills) {
            if (unallocated <= 0.0) break
            val due = (b.totalBillAmount - b.paidAmount).coerceAtLeast(0.0)
            if (unallocated >= due) {
                val updatedBill = b.copy(paidAmount = b.totalBillAmount, status = "PAID")
                rentDao.updateBill(updatedBill)
                unallocated -= due
            } else {
                val updatedBill = b.copy(paidAmount = b.paidAmount + unallocated, status = "PARTIAL")
                rentDao.updateBill(updatedBill)
                unallocated = 0.0
            }
        }

        // Recalculate currentDueBalance accurately
        val priorDue = renter.currentDueBalance.coerceAtLeast(0.0)
        val allRenterBills = rentDao.getBillsForRenterList(renterId)

        val newBalance = if (amount >= priorDue && priorDue > 0.0) {
            if (amount > priorDue) {
                val surplus = amount - priorDue
                val existingAdvance = if (renter.currentDueBalance < 0.0) -renter.currentDueBalance else 0.0
                -(existingAdvance + surplus)
            } else {
                0.0
            }
        } else if (unallocated > 0.0) {
            val existingAdvance = if (renter.currentDueBalance < 0.0) -renter.currentDueBalance else 0.0
            -(existingAdvance + unallocated)
        } else {
            if (allRenterBills.isEmpty()) 0.0 else maxOf(0.0, priorDue - amount)
        }

        // If balance is <= 0, ensure all bills are marked PAID
        if (newBalance <= 0.0) {
            for (b in allRenterBills) {
                if (b.status != "PAID") {
                    rentDao.updateBill(b.copy(paidAmount = b.totalBillAmount, status = "PAID"))
                }
            }
        }

        val defaultTitle = when (paymentCategory.uppercase(Locale.ROOT)) {
            "ELECTRICITY" -> "⚡ Electricity Bill Payment"
            "RENT" -> "🏠 Room Rent Payment"
            "ADVANCE_RENT" -> "💰 Advance Rent Credit"
            else -> "Room Rent & Bill Payment"
        }

        val finalRemarks = when {
            remarks.isNotBlank() -> remarks
            unallocated > 0.0 -> "$defaultTitle (₹${"%,.0f".format(unallocated)} Advance Credit)"
            else -> defaultTitle
        }

        val paymentId = allocateUniqueId { rentDao.paymentExists(it) }
        val paymentLog = PaymentLogEntity(
            id = paymentId,
            renterId = renter.id,
            renterName = renter.fullName,
            roomNumber = renter.roomNumber,
            amountPaid = amount,
            paymentMode = paymentMode,
            paymentDate = paymentDateMs,
            paymentDateFormatted = dateStr,
            billId = targetBillId,
            remarks = finalRemarks,
            transactionRef = transactionRef,
            paidBy = "OWNER",
            billMonthYear = targetBill?.billMonthYear.orEmpty(),
            billingPeriod = targetBill?.billingPeriod.orEmpty()
        )
        rentDao.insertPayment(paymentLog)

        rentDao.updateRenter(renter.copy(currentDueBalance = newBalance))
        return paymentLog
    }

    suspend fun generateBill(bill: BillEntity): Long {
        val subId = bill.submissionId?.trim()
        if (!subId.isNullOrEmpty()) {
            val existingForSubmission = rentDao.getBillBySubmissionId(subId)
            if (existingForSubmission != null) {
                return existingForSubmission.id.toLong()
            }
        }

        val renter = rentDao.getRenterById(bill.renterId)
        val grossCharges = bill.rentAmount + bill.electricityCost + bill.waterCharge + bill.otherCharge
        val availableAdvance = if (renter != null && renter.currentDueBalance < 0.0) -renter.currentDueBalance else 0.0
        val advanceToAdjust = if (bill.advanceAdjusted > 0.0) {
            bill.advanceAdjusted
        } else {
            minOf(availableAdvance, grossCharges)
        }
        val netPayable = (grossCharges - advanceToAdjust).coerceAtLeast(0.0)
        val isCoveredByAdvance = netPayable <= 0.0
        val billStatus = if (isCoveredByAdvance) "PAID" else (if (bill.status == "PAID") "PAID" else "UNPAID")
        val paidAmt = if (isCoveredByAdvance) 0.0 else (if (bill.status == "PAID") netPayable else bill.paidAmount)
        val finalBillId = if (bill.id <= 0) {
            allocateUniqueId { rentDao.billExists(it) }
        } else {
            bill.id
        }

        // Ensure totalBillAmount stores strictly netPayable (current charges after advance)
        val finalBill = bill.copy(
            id = finalBillId,
            advanceAdjusted = advanceToAdjust,
            totalBillAmount = netPayable,
            paidAmount = paidAmt,
            status = billStatus
        )

        val generatedId = rentDao.insertBill(finalBill)

        if (renter != null) {
            val previousDue = renter.currentDueBalance.coerceAtLeast(0.0)
            val remainingAdvance = (availableAdvance - advanceToAdjust).coerceAtLeast(0.0)

            val newBalance = if (remainingAdvance > 0.0) {
                -remainingAdvance
            } else {
                (netPayable + previousDue).coerceAtLeast(0.0)
            }

            val updatedMeter = if (finalBill.currentElectricityMeter > 0) {
                maxOf(renter.initialElectricityMeter, finalBill.currentElectricityMeter)
            } else {
                renter.initialElectricityMeter
            }
            rentDao.updateRenter(
                renter.copy(
                    currentDueBalance = newBalance,
                    initialElectricityMeter = updatedMeter
                )
            )
        }
        return generatedId
    }

    suspend fun addExpense(expense: ExpenseEntity): Long {
        val assigned = if (expense.id <= 0) {
            expense.copy(id = allocateUniqueId { rentDao.expenseExists(it) })
        } else {
            expense
        }
        return rentDao.insertExpense(assigned)
    }

    suspend fun deleteExpense(expense: ExpenseEntity) = rentDao.deleteExpense(expense)

    suspend fun clearAllData() {
        rentDao.deleteAllPastRenters()
        rentDao.deleteAllPayments()
        rentDao.deleteAllBills()
        rentDao.deleteAllRenters()
        rentDao.deleteAllRooms()
        rentDao.deleteAllExpenses()
    }
}
