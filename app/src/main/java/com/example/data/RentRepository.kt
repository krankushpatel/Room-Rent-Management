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
        paymentCategory: String = "RENT" // "ADVANCE" or "RENT"
    ) {
        val renter = rentDao.getRenterById(renterId) ?: return
        val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
        val dateStr = dateFormat.format(Date(paymentDateMs))

        val isAdvance = paymentCategory.equals("ADVANCE", ignoreCase = true)

        if (isAdvance) {
            val updatedSecurityPaid = (renter.securityPaid + amount).coerceAtMost(renter.totalSecurityAgreed)
            val defaultNote = if (remarks.isNotBlank()) remarks else "Advance / Security Deposit Received"

            val paymentLog = PaymentLogEntity(
                renterId = renter.id,
                renterName = renter.fullName,
                roomNumber = renter.roomNumber,
                amountPaid = amount,
                paymentMode = paymentMode,
                paymentDate = paymentDateMs,
                paymentDateFormatted = dateStr,
                billId = null,
                remarks = defaultNote
            )
            rentDao.insertPayment(paymentLog)

            // If renter has no bills, currentDueBalance must strictly be 0.0
            val renterBills = rentDao.getBillsForRenterList(renterId)
            val updatedDue = if (renterBills.isEmpty()) {
                0.0
            } else {
                renter.currentDueBalance
            }

            val newPromiseDate = if (updatedSecurityPaid >= renter.totalSecurityAgreed) null else renter.securityPromiseDate

            rentDao.updateRenter(
                renter.copy(
                    securityPaid = updatedSecurityPaid,
                    securityPaidDate = dateStr,
                    securityPromiseDate = newPromiseDate,
                    currentDueBalance = updatedDue
                )
            )
        } else {
            // Rent / Bill Payment
            val unpaidBills = rentDao.getUnpaidBillsForRenter(renterId)
            val targetBillId = unpaidBills.firstOrNull()?.id ?: rentDao.getBillsForRenterList(renterId).maxByOrNull { it.id }?.id

            val paymentLog = PaymentLogEntity(
                renterId = renter.id,
                renterName = renter.fullName,
                roomNumber = renter.roomNumber,
                amountPaid = amount,
                paymentMode = paymentMode,
                paymentDate = paymentDateMs,
                paymentDateFormatted = dateStr,
                billId = targetBillId,
                remarks = if (remarks.isNotBlank()) remarks else "Room Rent Payment"
            )
            rentDao.insertPayment(paymentLog)

            var unallocated = amount
            for (b in unpaidBills) {
                if (unallocated <= 0.0) break
                val due = b.totalBillAmount - b.paidAmount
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

            // Recalculate currentDueBalance strictly from all remaining unpaid bills
            val allRenterBills = rentDao.getBillsForRenterList(renterId)
            val remainingUnpaidSum = allRenterBills.sumOf { (it.totalBillAmount - it.paidAmount).coerceAtLeast(0.0) }
            val newBalance = if (allRenterBills.isEmpty()) 0.0 else remainingUnpaidSum

            // If balance is <= 0, ensure all bills are marked PAID
            if (newBalance <= 0.0) {
                for (b in allRenterBills) {
                    if (b.status != "PAID") {
                        rentDao.updateBill(b.copy(paidAmount = b.totalBillAmount, status = "PAID"))
                    }
                }
            }

            rentDao.updateRenter(renter.copy(currentDueBalance = newBalance))
        }
    }

    suspend fun generateBill(bill: BillEntity): Long {
        val generatedId = rentDao.insertBill(bill)
        // Increase balance for renter and update latest meter reading
        val renter = rentDao.getRenterById(bill.renterId)
        if (renter != null) {
            val netCurrentBillCharges = bill.rentAmount + bill.electricityCost + bill.waterCharge + bill.otherCharge
            val newBalance = if (bill.totalBillAmount >= (renter.currentDueBalance + netCurrentBillCharges)) {
                bill.totalBillAmount
            } else {
                renter.currentDueBalance + netCurrentBillCharges
            }
            val updatedMeter = if (bill.currentElectricityMeter > 0) {
                maxOf(renter.initialElectricityMeter, bill.currentElectricityMeter)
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
