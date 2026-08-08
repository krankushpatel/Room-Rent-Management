package com.example.data

import com.example.data.dao.RentDao
import com.example.data.model.BillEntity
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
        rentDao.deleteRenter(renter)
        rentDao.deleteBillsForRenter(renter.id)
        rentDao.deletePaymentsForRenter(renter.id)
        if (renter.roomNumber.isNotBlank()) {
            val room = rentDao.getRoomByNumber(renter.roomNumber)
            if (room != null) {
                val remainingActiveRenters = rentDao.getAllRentersList()
                    .filter { it.status == "ACTIVE" && it.id != renter.id && it.roomNumber.equals(renter.roomNumber, ignoreCase = true) }
                if (remainingActiveRenters.isEmpty()) {
                    rentDao.updateRoom(room.copy(isOccupied = false))
                }
            }
        }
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
        paymentDateMs: Long = System.currentTimeMillis()
    ) {
        val renter = rentDao.getRenterById(renterId) ?: return
        val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
        val dateStr = dateFormat.format(Date(paymentDateMs))

        val paymentLog = PaymentLogEntity(
            renterId = renter.id,
            renterName = renter.fullName,
            roomNumber = renter.roomNumber,
            amountPaid = amount,
            paymentMode = paymentMode,
            paymentDate = paymentDateMs,
            paymentDateFormatted = dateStr,
            remarks = remarks
        )
        rentDao.insertPayment(paymentLog)

        // Reduce balance
        val rawNewBalance = renter.currentDueBalance - amount
        val newBalance = if (rawNewBalance < 0.001 && rawNewBalance > -0.001) 0.0 else rawNewBalance
        rentDao.updateRenter(renter.copy(currentDueBalance = newBalance))

        // Update unpaid bills status for this renter
        val unpaidBills = rentDao.getUnpaidBillsForRenter(renterId)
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

        // If balance is <= 0, mark all bills as PAID
        if (newBalance <= 0.0) {
            val allRenterBills = rentDao.getBillsForRenterList(renterId)
            for (b in allRenterBills) {
                if (b.status != "PAID") {
                    rentDao.updateBill(b.copy(paidAmount = b.totalBillAmount, status = "PAID"))
                }
            }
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

    suspend fun clearAllData() {
        rentDao.deleteAllPayments()
        rentDao.deleteAllBills()
        rentDao.deleteAllRenters()
        rentDao.deleteAllRooms()
    }
}
