package com.example.data.dao

import androidx.room.*
import com.example.data.model.BillEntity
import com.example.data.model.ExpenseEntity
import com.example.data.model.PastRenterEntity
import com.example.data.model.PaymentLogEntity
import com.example.data.model.RenterEntity
import com.example.data.model.RoomEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface RentDao {

    // ROOMS
    @Query("SELECT * FROM rooms ORDER BY roomNumber ASC")
    fun getAllRooms(): Flow<List<RoomEntity>>

    @Query("SELECT * FROM rooms")
    suspend fun getAllRoomsList(): List<RoomEntity>

    @Query("SELECT * FROM rooms WHERE roomNumber = :roomNumber LIMIT 1")
    suspend fun getRoomByNumber(roomNumber: String): RoomEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoom(room: RoomEntity): Long

    @Update
    suspend fun updateRoom(room: RoomEntity)

    @Delete
    suspend fun deleteRoom(room: RoomEntity)

    // RENTERS
    @Query("SELECT * FROM renters ORDER BY roomNumber ASC")
    fun getAllRenters(): Flow<List<RenterEntity>>

    @Query("SELECT * FROM renters")
    suspend fun getAllRentersList(): List<RenterEntity>

    @Query("SELECT * FROM renters WHERE id = :renterId LIMIT 1")
    suspend fun getRenterById(renterId: Int): RenterEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRenter(renter: RenterEntity): Long

    @Update
    suspend fun updateRenter(renter: RenterEntity)

    @Delete
    suspend fun deleteRenter(renter: RenterEntity)

    // BILLS
    @Query("SELECT * FROM bills ORDER BY createdDate DESC")
    fun getAllBills(): Flow<List<BillEntity>>

    @Query("SELECT * FROM bills")
    suspend fun getAllBillsList(): List<BillEntity>

    @Query("SELECT * FROM bills WHERE renterId = :renterId ORDER BY createdDate DESC")
    fun getBillsForRenter(renterId: Int): Flow<List<BillEntity>>

    @Query("SELECT * FROM bills WHERE renterId = :renterId ORDER BY createdDate ASC")
    suspend fun getBillsForRenterList(renterId: Int): List<BillEntity>

    @Query("SELECT * FROM bills WHERE renterId = :renterId AND status != 'PAID' ORDER BY createdDate ASC")
    suspend fun getUnpaidBillsForRenter(renterId: Int): List<BillEntity>

    @Query("SELECT * FROM bills WHERE renterId = :renterId ORDER BY createdDate DESC LIMIT 1")
    suspend fun getLatestBillForRenter(renterId: Int): BillEntity?

    @Query("SELECT * FROM bills WHERE id = :billId LIMIT 1")
    suspend fun getBillById(billId: Int): BillEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBill(bill: BillEntity): Long

    @Update
    suspend fun updateBill(bill: BillEntity)

    @Query("DELETE FROM bills WHERE renterId = :renterId")
    suspend fun deleteBillsForRenter(renterId: Int)

    // PAYMENTS
    @Query("SELECT * FROM payment_logs ORDER BY paymentDate DESC")
    fun getAllPayments(): Flow<List<PaymentLogEntity>>

    @Query("SELECT * FROM payment_logs")
    suspend fun getAllPaymentsList(): List<PaymentLogEntity>

    @Query("SELECT * FROM payment_logs WHERE renterId = :renterId ORDER BY paymentDate DESC")
    fun getPaymentsForRenter(renterId: Int): Flow<List<PaymentLogEntity>>

    @Query("SELECT * FROM payment_logs ORDER BY paymentDate DESC LIMIT 1")
    suspend fun getLatestPayment(): PaymentLogEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPayment(payment: PaymentLogEntity): Long

    @Query("DELETE FROM payment_logs WHERE renterId = :renterId")
    suspend fun deletePaymentsForRenter(renterId: Int)

    // EXPENSES
    @Query("SELECT * FROM expenses ORDER BY dateMs DESC")
    fun getAllExpenses(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses")
    suspend fun getAllExpensesList(): List<ExpenseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpense(expense: ExpenseEntity): Long

    @Delete
    suspend fun deleteExpense(expense: ExpenseEntity)

    // PAST RENTERS
    @Query("SELECT * FROM past_renters ORDER BY endedDateMs DESC")
    fun getAllPastRenters(): Flow<List<PastRenterEntity>>

    @Query("SELECT * FROM past_renters")
    suspend fun getAllPastRentersList(): List<PastRenterEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPastRenter(pastRenter: PastRenterEntity): Long

    @Delete
    suspend fun deletePastRenter(pastRenter: PastRenterEntity)

    @Query("DELETE FROM past_renters")
    suspend fun deleteAllPastRenters()

    // CLEAR ALL DATA
    @Query("DELETE FROM rooms")
    suspend fun deleteAllRooms()

    @Query("DELETE FROM renters")
    suspend fun deleteAllRenters()

    @Query("DELETE FROM bills")
    suspend fun deleteAllBills()

    @Query("DELETE FROM payment_logs")
    suspend fun deleteAllPayments()

    @Query("DELETE FROM expenses")
    suspend fun deleteAllExpenses()
}
