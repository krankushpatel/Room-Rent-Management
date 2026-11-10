package com.example.data

import com.example.data.dao.RentDao
import com.example.data.model.BillEntity
import com.example.data.model.ExpenseEntity
import com.example.data.model.PastRenterEntity
import com.example.data.model.PaymentLogEntity
import com.example.data.model.RenterEntity
import com.example.data.model.RoomEntity
import kotlinx.coroutines.flow.Flow
import java.text.SimpleDateFormat
import java.util.*

class RentRepository(private val rentDao: RentDao) {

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
    suspend fun updateBill(bill: BillEntity) = rentDao.updateBill(bill)
    fun getPaymentsForRenter(renterId: Int): Flow<List<PaymentLogEntity>> = rentDao.getPaymentsForRenter(renterId)
    suspend fun getLatestPayment(): PaymentLogEntity? = rentDao.getLatestPayment()

    suspend fun getRenterById(renterId: Int): RenterEntity? = rentDao.getRenterById(renterId)
    suspend fun getRoomByNumber(roomNumber: String): RoomEntity? = rentDao.getRoomByNumber(roomNumber)
    suspend fun insertRoom(room: RoomEntity) = rentDao.insertRoom(room)
    suspend fun updateRoom(room: RoomEntity) = rentDao.updateRoom(room)
    suspend fun deleteRoom(room: RoomEntity) = rentDao.deleteRoom(room)

    suspend fun addRenter(renter: RenterEntity): Long {
        val renterId = rentDao.insertRenter(renter)
        val finalRenterId = renterId.toInt()

        // If initial security was paid upon adding renter, log initial receipt
        if (renter.securityPaid > 0) {
            val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
            val dateStr = renter.securityPaidDate.ifBlank { dateFormat.format(Date()) }
            val paymentLog = PaymentLogEntity(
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

        if (renter.roomNumber.isNotBlank()) {
            val room = rentDao.getRoomByNumber(renter.roomNumber)
            if (room != null) {
                rentDao.updateRoom(room.copy(isOccupied = true))
            } else {
                rentDao.insertRoom(
                    RoomEntity(
                        roomNumber = renter.roomNumber,
                        isOccupied = true,
                        defaultMonthlyRent = renter.monthlyRent,
                        defaultWaterBill = renter.fixedWaterCharge,
                        electricityUnitRate = renter.electricityUnitRate
                    )
                )
            }
        }
        return renterId
    }

    suspend fun updateRenter(renter: RenterEntity) = rentDao.updateRenter(renter)

    suspend fun deleteRenter(renter: RenterEntity) {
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

        val endDateStr = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())

        val pastRenter = PastRenterEntity(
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
        if (renter.roomNumber.isNotBlank()) {
            val room = rentDao.getRoomByNumber(renter.roomNumber)
            val remainingActiveRenters = rentDao.getAllRentersList()
                .filter { it.status == "ACTIVE" && it.id != renter.id && it.roomNumber.equals(renter.roomNumber, ignoreCase = true) }
            if (remainingActiveRenters.isEmpty()) {
                if (room != null) {
                    val updatedRoom = room.copy(isOccupied = false)
                    rentDao.updateRoom(updatedRoom)
                } else {
                    val newVacantRoom = RoomEntity(
                        roomNumber = renter.roomNumber,
                        isOccupied = false,
                        defaultMonthlyRent = renter.monthlyRent,
                        defaultWaterBill = renter.fixedWaterCharge,
                        electricityUnitRate = renter.electricityUnitRate
                    )
                    rentDao.insertRoom(newVacantRoom)
                }
            }
        }
    }

    suspend fun deletePastRenter(pastRenter: PastRenterEntity) {
        rentDao.deletePastRenter(pastRenter)
    }

    suspend fun settleDepositRefund(
        renterId: Int,
        refundAmount: Double,
        deductionAmount: Double,
        remarks: String
    ) {
        val renter = rentDao.getRenterById(renterId) ?: return
        val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
        val dateStr = dateFormat.format(Date())

        val paymentLog = PaymentLogEntity(
            renterId = renter.id,
            renterName = renter.fullName,
            roomNumber = renter.roomNumber,
            amountPaid = refundAmount,
            paymentMode = "REFUND",
            paymentDate = System.currentTimeMillis(),
            paymentDateFormatted = dateStr,
            remarks = "Security Deposit Refunded (Deduction: ₹${"%.0f".format(deductionAmount)}). $remarks".trim()
        )
        rentDao.insertPayment(paymentLog)

        rentDao.updateRenter(renter.copy(securityPaid = 0.0))
    }

    suspend fun recordPayment(
        renterId: Int,
        amount: Double,
        paymentMode: String,
        remarks: String,
        paymentDateMs: Long = System.currentTimeMillis(),
        paymentCategory: String = "RENT", // "ADVANCE" or "RENT"
        transactionRef: String = ""
    ) {
        val renter = rentDao.getRenterById(renterId) ?: return
        val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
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

            val defaultNote = if (remarks.isNotBlank()) remarks else "Advance / Security Deposit Received"
            val secPaymentLog = PaymentLogEntity(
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

            val renterWithUpdatedSecurity = renter.copy(
                securityPaid = updatedSecurityPaid,
                securityPaidDate = dateStr,
                securityPromiseDate = newPromiseDate
            )
            rentDao.updateRenter(renterWithUpdatedSecurity)

            // If there's surplus after paying security, allocate surplus to bills / rent balance
            if (surplus > 0.0) {
                allocateBillPayment(
                    renter = renterWithUpdatedSecurity,
                    amount = surplus,
                    paymentMode = paymentMode,
                    paymentDateMs = paymentDateMs,
                    dateStr = dateStr,
                    paymentCategory = "RENT",
                    remarks = "Surplus payment from advance (₹${"%,.0f".format(surplus)})",
                    transactionRef = transactionRef.trim()
                )
            }
        } else {
            // Rent / Utility / Advance Rent Payment
            allocateBillPayment(
                renter = renter,
                amount = amount,
                paymentMode = paymentMode,
                paymentDateMs = paymentDateMs,
                dateStr = dateStr,
                paymentCategory = paymentCategory,
                remarks = remarks,
                transactionRef = transactionRef.trim()
            )
        }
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
    ) {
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
        val targetBillId = unpaidBills.firstOrNull()?.id ?: rentDao.getBillsForRenterList(renterId).maxByOrNull { it.id }?.id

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
        val remainingUnpaidSum = allRenterBills.sumOf { (it.totalBillAmount - it.paidAmount).coerceAtLeast(0.0) }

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

        val paymentLog = PaymentLogEntity(
            renterId = renter.id,
            renterName = renter.fullName,
            roomNumber = renter.roomNumber,
            amountPaid = amount,
            paymentMode = paymentMode,
            paymentDate = paymentDateMs,
            paymentDateFormatted = dateStr,
            billId = targetBillId,
            remarks = finalRemarks,
            transactionRef = transactionRef
        )
        rentDao.insertPayment(paymentLog)

        rentDao.updateRenter(renter.copy(currentDueBalance = newBalance))
    }

    suspend fun generateBill(bill: BillEntity): Long {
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

        // Ensure totalBillAmount stores strictly netPayable (current charges after advance)
        val finalBill = bill.copy(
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

    suspend fun addExpense(expense: ExpenseEntity): Long = rentDao.insertExpense(expense)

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
