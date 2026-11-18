package com.example

import com.example.data.FirestoreSyncRepository
import com.example.data.GoogleDriveRepository
import com.example.data.RentRepository
import com.example.data.dao.RentDao
import com.example.data.model.BillEntity
import com.example.data.model.ExpenseEntity
import com.example.data.model.PastRenterEntity
import com.example.data.model.PaymentLogEntity
import com.example.data.model.RenterEntity
import com.example.data.model.RoomEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

/**
 * Example local unit test, which will execute on the development machine (host).
 *
 * See [testing documentation](http://d.android.com/tools/testing).
 */
class ExampleUnitTest {
  @Test
  fun addition_isCorrect() {
    assertEquals(4, 2 + 2)
  }

  @Test
  fun propertyCode_hasFourDigitsThenFourUppercaseLetters() {
    val pattern = Regex("^\\d{4}-[A-Z]{4}$")
    repeat(100) {
      val generated = FirestoreSyncRepository.generateFormattedPropertyCode()
      assertTrue("Expected XXXX-AAAA format but got $generated", pattern.matches(generated))
      val clean = FirestoreSyncRepository.cleanPropertyCode(generated)
      assertEquals(8, clean.length)
      assertTrue(FirestoreSyncRepository.isValidPropertyCodeFormat(clean))
      assertEquals(generated, FirestoreSyncRepository.formatPropertyCode(clean))
    }
  }

  @Test
  fun propertyCode_validationAcceptsNewAndLegacyFormats_rejectsInvalid() {
    assertTrue(FirestoreSyncRepository.isValidPropertyCodeFormat("4829-xkmp"))
    assertTrue(FirestoreSyncRepository.isValidPropertyCodeFormat("0042ABCD"))
    assertTrue(FirestoreSyncRepository.isValidPropertyCodeFormat("1234-5678"))

    assertFalse(FirestoreSyncRepository.isValidPropertyCodeFormat("ABCD1234"))
    assertFalse(FirestoreSyncRepository.isValidPropertyCodeFormat("1234ABC"))
    assertFalse(FirestoreSyncRepository.isValidPropertyCodeFormat("1234567A"))
  }

  @Test
  fun generateBill_sameSubmissionIdTwice_createsSingleBillAndChargesOnce() = runBlocking {
    val fakeDao = InMemoryRentDao()
    fakeDao.renters.add(
      RenterEntity(
        id = 7,
        fullName = "Rohan Kumar",
        mobileNumber = "9876543210",
        roomNumber = "101",
        monthlyRent = 5000.0,
        moveInDate = "01 Nov 2026",
        totalSecurityAgreed = 5000.0,
        securityPaid = 5000.0,
        securityPaidDate = "01 Nov 2026",
        initialElectricityMeter = 100.0,
        currentDueBalance = 0.0
      )
    )
    val repo = RentRepository(fakeDao)

    val billRequest = BillEntity(
      renterId = 7,
      renterName = "Rohan Kumar",
      roomNumber = "101",
      billMonthYear = "November 2026",
      rentAmount = 5000.0,
      previousElectricityMeter = 100.0,
      currentElectricityMeter = 150.0,
      electricityUnits = 50.0,
      electricityCost = 400.0,
      waterCharge = 200.0,
      totalBillAmount = 5600.0,
      generatedBy = "RENTER",
      submissionId = "sub_abc123_999"
    )

    val firstBillId = repo.generateBill(billRequest)
    val secondBillId = repo.generateBill(billRequest)

    assertEquals(firstBillId, secondBillId)
    assertEquals(1, fakeDao.bills.size)
    assertEquals(5600.0, fakeDao.getRenterById(7)?.currentDueBalance ?: 0.0, 0.01)
    assertEquals(150.0, fakeDao.getRenterById(7)?.initialElectricityMeter ?: 0.0, 0.01)
  }

  @Test
  fun addRenter_allottedVacantRoom_linksRoomIdAndMarksRoomOccupied() = runBlocking {
    val fakeDao = InMemoryRentDao()
    fakeDao.rooms.add(
      RoomEntity(
        id = 10,
        roomNumber = "G-2",
        isOccupied = false,
        defaultMonthlyRent = 6500.0,
        defaultWaterBill = 150.0,
        electricityUnitRate = 9.0
      )
    )
    val repo = RentRepository(fakeDao)

    val renterId = repo.addRenter(
      RenterEntity(
        fullName = "Aman Verma",
        mobileNumber = "9988776655",
        roomId = 10,
        roomNumber = "G-2",
        monthlyRent = 6500.0,
        moveInDate = "14 Nov 2026",
        totalSecurityAgreed = 0.0,
        securityPaid = 0.0,
        securityPaidDate = "14 Nov 2026"
      )
    ).toInt()

    val savedRenter = repo.getRenterById(renterId)
    val allottedRoom = repo.getRoomById(10)
    assertNotNull(savedRenter)
    assertEquals(10, savedRenter?.roomId)
    assertEquals("G-2", savedRenter?.roomNumber)
    assertEquals(1, fakeDao.rooms.size)
    assertTrue(allottedRoom?.isOccupied == true)
  }

  @Test
  fun addRenter_noVacantRoomSelected_createsRoomWithRequestedNameAndLinks() = runBlocking {
    val fakeDao = InMemoryRentDao()
    val repo = RentRepository(fakeDao)

    val renterId = repo.addRenter(
      RenterEntity(
        fullName = "Neha Singh",
        mobileNumber = "9123456789",
        roomId = null,
        roomNumber = "101",
        monthlyRent = 5000.0,
        moveInDate = "14 Nov 2026",
        totalSecurityAgreed = 0.0,
        securityPaid = 0.0,
        securityPaidDate = "14 Nov 2026"
      )
    ).toInt()

    val savedRenter = repo.getRenterById(renterId)
    val createdRoom = repo.getRoomByNumber("101")
    assertNotNull(createdRoom)
    assertEquals(createdRoom?.id, savedRenter?.roomId)
    assertEquals("101", savedRenter?.roomNumber)
    assertTrue(createdRoom?.isOccupied == true)
  }

  @Test
  fun renterKycUtils_completenessAndHelpers_workAsExpected() {
    val baseRenter = RenterEntity(
      id = 1,
      fullName = "Rahul Sharma",
      mobileNumber = "9876543210",
      roomNumber = "102",
      monthlyRent = 5000.0,
      moveInDate = "14 Nov 2026",
      totalSecurityAgreed = 0.0,
      securityPaid = 0.0,
      securityPaidDate = "14 Nov 2026"
    )
    assertFalse(com.example.util.RenterKycUtils.isRenterKycComplete(baseRenter))

    val missingDoc = baseRenter.copy(
      familyAadharNumber = "123456789012",
      villageStreet = "Station Road",
      district = "Patna",
      pincode = "800001"
    )
    assertFalse(com.example.util.RenterKycUtils.isRenterKycComplete(missingDoc))

    val completeKyc = missingDoc.copy(
      familyAadharPhotoUri = "file:///aadhar_front.jpg"
    )
    assertTrue(com.example.util.RenterKycUtils.isRenterKycComplete(completeKyc))
    assertEquals("XXXX XXXX 9012", com.example.util.RenterKycUtils.maskAadhar("123456789012"))

    assertEquals("Family", com.example.util.RenterKycUtils.normalizeTenantCategory("FAMILY"))
    assertEquals("Bachelor", com.example.util.RenterKycUtils.normalizeTenantCategory("bachelor"))

    assertTrue(com.example.util.RenterKycUtils.isAvatarKey("avatar_3"))
    assertFalse(com.example.util.RenterKycUtils.isImageUriOrDataUrl("avatar_3"))
    assertTrue(com.example.util.RenterKycUtils.isImageUriOrDataUrl("data:image/jpeg;base64,abc"))

    val encoded = com.example.util.RenterKycUtils.encodeRoommatesSummary(
      listOf(
        com.example.util.KycRoommateEntry(name = "Amit", aadharNumber = "111122223333"),
        com.example.util.KycRoommateEntry(name = "Ravi", aadharNumber = "444455556666")
      )
    )
    val decoded = com.example.util.RenterKycUtils.parseRoommatesSummary(encoded)
    assertEquals(2, decoded.size)
    assertEquals("Amit", decoded[0].name)
    assertEquals("111122223333", decoded[0].aadharNumber)
    assertEquals("Ravi", decoded[1].name)
  }

  @Test
  fun smartMeterMonth_staysOnRejectedMonthUntilApprovedOrBilled() {
    val renter = RenterEntity(
      id = 5,
      fullName = "Suman Devi",
      mobileNumber = "9876543210",
      roomNumber = "201",
      monthlyRent = 5000.0,
      moveInDate = "01 Aug 2026",
      totalSecurityAgreed = 5000.0,
      securityPaid = 5000.0,
      securityPaidDate = "01 Aug 2026"
    )
    val septBill = BillEntity(
      id = 1,
      renterId = 5,
      renterName = "Suman Devi",
      roomNumber = "201",
      billMonthYear = "September 2026",
      rentAmount = 5000.0,
      currentElectricityMeter = 120.0,
      totalBillAmount = 5400.0,
      createdDate = 1000L
    )
    val octBillAlreadyDone = BillEntity(
      id = 2,
      renterId = 5,
      renterName = "Suman Devi",
      roomNumber = "201",
      billMonthYear = "October 2026",
      rentAmount = 5000.0,
      currentElectricityMeter = 170.0,
      totalBillAmount = 5600.0,
      createdDate = 1500L
    )
    val rejectedOctSub = com.example.data.model.MeterSubmissionItem(
      submissionId = "sub_oct_1",
      ownerUid = "owner_1",
      renterUid = "renter_1",
      renterId = 5,
      renterName = "Suman Devi",
      roomNumber = "201",
      billMonthYear = "October 2026",
      status = "REJECTED",
      rejectionReason = "Blurry photo",
      createdAt = 2000L
    )

    // Even if there was an older October bill or September bill, a later REJECTED submission for October keeps October selected
    val smartMonthWithReject = com.example.util.RentBillingUtils.getSmartMeterSubmissionMonth(
      renter = renter,
      bills = listOf(septBill),
      submissions = listOf(rejectedOctSub)
    )
    assertEquals("October 2026", smartMonthWithReject)

    // Once October is approved later (or billed later), smart month advances to November 2026
    val approvedOctSub = rejectedOctSub.copy(
      submissionId = "sub_oct_2",
      status = "APPROVED",
      createdAt = 3000L
    )
    val smartMonthAfterApprove = com.example.util.RentBillingUtils.getSmartMeterSubmissionMonth(
      renter = renter,
      bills = listOf(septBill, octBillAlreadyDone.copy(createdDate = 3100L)),
      submissions = listOf(rejectedOctSub, approvedOctSub)
    )
    assertEquals("November 2026", smartMonthAfterApprove)
  }

  @Test
  fun nextBillMonth_oldMoveInWithNoBills_usesCurrentMonth_andRecommendsUtilityOnlyWhenRentExists() {
    val nov2026Cal = java.util.Calendar.getInstance().apply {
      set(2026, java.util.Calendar.NOVEMBER, 16, 12, 0, 0)
    }
    val oldMoveInRenter = RenterEntity(
      id = 9,
      fullName = "Ramesh",
      mobileNumber = "9876543210",
      roomNumber = "105",
      monthlyRent = 4500.0,
      moveInDate = "01 Jan 2026",
      totalSecurityAgreed = 0.0,
      securityPaid = 0.0,
      securityPaidDate = "01 Jan 2026",
      initialElectricityMeter = 50.0
    )

    assertEquals(
      "November 2026",
      com.example.util.RentBillingUtils.getNextBillMonthYear(
        renter = oldMoveInRenter,
        bills = emptyList(),
        nowMillis = nov2026Cal.timeInMillis
      )
    )

    val existingUtilityOnlyBill = BillEntity(
      id = 10,
      renterId = 9,
      renterName = "Ramesh",
      roomNumber = "105",
      billMonthYear = "November 2026",
      billType = "UTILITY_ONLY",
      rentAmount = 0.0,
      currentElectricityMeter = 110.0,
      totalBillAmount = 480.0
    )
    assertEquals(
      "COMBINED",
      com.example.util.RentBillingUtils.getRecommendedBillTypeForMonth(
        oldMoveInRenter,
        listOf(existingUtilityOnlyBill),
        "November 2026"
      )
    )

    val existingRentBill = existingUtilityOnlyBill.copy(
      id = 11,
      billType = "COMBINED",
      rentAmount = 4500.0
    )
    assertEquals(
      "UTILITY_ONLY",
      com.example.util.RentBillingUtils.getRecommendedBillTypeForMonth(
        oldMoveInRenter,
        listOf(existingRentBill),
        "November 2026"
      )
    )

    // Latest meter reading uses chronological billMonthYear rather than higher ID
    val olderMonthHighIdBill = BillEntity(
      id = 99,
      renterId = 9,
      renterName = "Ramesh",
      roomNumber = "105",
      billMonthYear = "August 2026",
      rentAmount = 4500.0,
      currentElectricityMeter = 80.0,
      totalBillAmount = 4740.0,
      createdDate = 5000L
    )
    val newerMonthLowerIdBill = BillEntity(
      id = 12,
      renterId = 9,
      renterName = "Ramesh",
      roomNumber = "105",
      billMonthYear = "October 2026",
      rentAmount = 4500.0,
      currentElectricityMeter = 215.5,
      totalBillAmount = 5584.0,
      createdDate = 4000L
    )
    assertEquals(
      215.5,
      com.example.util.RentBillingUtils.getLatestMeterReading(
        oldMoveInRenter,
        listOf(olderMonthHighIdBill, newerMonthLowerIdBill)
      ),
      0.01
    )
  }

  @Test
  fun rentCycle_moveInDateAndFirstOfMonth_computeExpectedBillingWindows() {
    val moveInCycleRenter = RenterEntity(
      id = 20,
      fullName = "Karan",
      mobileNumber = "9876543210",
      roomNumber = "301",
      monthlyRent = 6000.0,
      moveInDate = "15 Nov 2026",
      totalSecurityAgreed = 6000.0,
      securityPaid = 6000.0,
      securityPaidDate = "15 Nov 2026",
      rentCycleType = "MOVE_IN_DATE"
    )
    val moveInPeriod = com.example.util.RentBillingUtils.calculateBillingPeriod(moveInCycleRenter, "November 2026")
    assertEquals("15th Nov 2026 to 15th Dec 2026", moveInPeriod.periodDisplay)
    assertEquals(6000.0, moveInPeriod.calculatedRent, 0.01)

    val firstCycleRenter = moveInCycleRenter.copy(rentCycleType = "MONTH_1ST")
    val firstMonthProrated = com.example.util.RentBillingUtils.calculateBillingPeriod(firstCycleRenter, "November 2026")
    assertEquals("15th Nov 2026 to 1st Dec 2026 (Prorated)", firstMonthProrated.periodDisplay)
    assertTrue(firstMonthProrated.isProrated)

    val nextMonthFirstToFirst = com.example.util.RentBillingUtils.calculateBillingPeriod(firstCycleRenter, "December 2026")
    assertEquals("1st Dec 2026 to 1st Jan 2027", nextMonthFirstToFirst.periodDisplay)
    assertEquals(6000.0, nextMonthFirstToFirst.calculatedRent, 0.01)
    assertFalse(nextMonthFirstToFirst.isProrated)
  }

  @Test
  fun multiDeviceIds_allocateCollisionFreeLargePositiveIds() = runBlocking {
    val fakeDao = InMemoryRentDao()
    val repo = RentRepository(fakeDao)

    val roomId = repo.insertRoom(
      RoomEntity(roomNumber = "101", defaultMonthlyRent = 5000.0)
    ).toInt()
    val renterId = repo.addRenter(
      RenterEntity(
        fullName = "Vikram",
        mobileNumber = "9876543210",
        roomId = roomId,
        roomNumber = "101",
        monthlyRent = 5000.0,
        moveInDate = "01 Nov 2026",
        totalSecurityAgreed = 5000.0,
        securityPaid = 5000.0,
        securityPaidDate = "01 Nov 2026",
        initialElectricityMeter = 100.0
      )
    ).toInt()
    val billId = repo.generateBill(
      BillEntity(
        renterId = renterId,
        renterName = "Vikram",
        roomNumber = "101",
        billMonthYear = "November 2026",
        rentAmount = 5000.0,
        previousElectricityMeter = 100.0,
        currentElectricityMeter = 120.0,
        electricityUnits = 20.0,
        electricityCost = 160.0,
        waterCharge = 100.0,
        totalBillAmount = 5260.0
      )
    ).toInt()
    val payments = repo.recordPayment(
      renterId = renterId,
      amount = 5260.0,
      paymentMode = "UPI",
      remarks = "November Rent"
    )
    val expenseId = repo.addExpense(
      ExpenseEntity(
        notes = "Water Pump Repair",
        category = "Maintenance",
        amount = 800.0,
        dateMs = System.currentTimeMillis(),
        dateFormatted = "15 Nov 2026"
      )
    ).toInt()

    assertTrue(roomId >= 100_000_000)
    assertTrue(renterId >= 100_000_000)
    assertTrue(billId >= 100_000_000)
    assertTrue(payments.isNotEmpty())
    assertTrue(payments.all { it.id >= 100_000_000 })
    assertTrue(expenseId >= 100_000_000)
    val allIds = listOf(roomId, renterId, billId, expenseId) + payments.map { it.id }
    assertEquals(allIds.size, allIds.distinct().size)
  }

  @Test
  fun settleDepositRefund_andReconciledSecurityPaid_doesNotRestoreSecurityOrCountAdvanceRent() = runBlocking {
    val fakeDao = InMemoryRentDao()
    val repo = RentRepository(fakeDao)

    val renterId = repo.addRenter(
      RenterEntity(
        fullName = "Suresh Yadav",
        mobileNumber = "9876543211",
        roomNumber = "202",
        monthlyRent = 6000.0,
        moveInDate = "01 Oct 2026",
        totalSecurityAgreed = 5000.0,
        securityPaid = 5000.0,
        securityPaidDate = "01 Oct 2026"
      )
    ).toInt()

    // Record ADVANCE_RENT (unlinked billId == null): must NOT inflate securityPaid
    val advRentPayments = repo.recordPayment(
      renterId = renterId,
      amount = 3000.0,
      paymentMode = "CASH",
      remarks = "Advance Rent Credit",
      paymentDateMs = System.currentTimeMillis() + 1000L,
      paymentCategory = "ADVANCE_RENT"
    )
    assertEquals(1, advRentPayments.size)
    val afterAdvRenter = repo.getRenterById(renterId)!!
    assertEquals(
      5000.0,
      FirestoreSyncRepository.computeReconciledSecurityPaid(afterAdvRenter, fakeDao.payments),
      0.01
    )

    // Settle deposit refund: must create REFUND log, set securityPaid = 0, and stay 0 on reconciliation
    val refundLog = repo.settleDepositRefund(
      renterId = renterId,
      refundAmount = 4500.0,
      deductionAmount = 500.0,
      remarks = "Wall paint deduction"
    )
    assertNotNull(refundLog)
    assertEquals("REFUND", refundLog?.paymentMode)
    assertEquals(4500.0, refundLog?.amountPaid ?: 0.0, 0.01)

    val settledRenter = repo.getRenterById(renterId)!!
    assertEquals(0.0, settledRenter.securityPaid, 0.01)
    assertFalse(FirestoreSyncRepository.isSecurityDepositReceiptPayment(refundLog!!))
    assertEquals(
      0.0,
      FirestoreSyncRepository.computeReconciledSecurityPaid(settledRenter, fakeDao.payments),
      0.01
    )
    // Even if a stale cloud/local snapshot still had securityPaid = 5000 before sync,
    // reconciliation with the REFUND payment resolves securityPaid to 0.0.
    assertEquals(
      0.0,
      FirestoreSyncRepository.computeReconciledSecurityPaid(
        settledRenter.copy(securityPaid = 5000.0),
        fakeDao.payments
      ),
      0.01
    )
  }

  @Test
  fun googleDriveQueryEscape_escapesBackslashesAndApostrophes() {
    assertEquals(
      "O\\'Connor\\\\Room 101\\'s",
      GoogleDriveRepository.escapeDriveQueryValue("O'Connor\\Room 101's")
    )
    assertEquals("PlainRoom_102", GoogleDriveRepository.escapeDriveQueryValue("PlainRoom_102"))
  }

  @Test
  fun daoDeleteById_removesSyncedEntitiesCleanly() = runBlocking {
    val fakeDao = InMemoryRentDao()
    fakeDao.insertRoom(RoomEntity(id = 101, roomNumber = "101"))
    fakeDao.insertRenter(
      RenterEntity(
        id = 201,
        fullName = "Meera",
        mobileNumber = "9000000000",
        roomNumber = "101",
        monthlyRent = 4000.0,
        moveInDate = "01 Nov 2026",
        totalSecurityAgreed = 0.0,
        securityPaid = 0.0,
        securityPaidDate = "01 Nov 2026"
      )
    )
    fakeDao.insertBill(
      BillEntity(
        id = 301,
        renterId = 201,
        renterName = "Meera",
        roomNumber = "101",
        billMonthYear = "November 2026",
        rentAmount = 4000.0,
        totalBillAmount = 4000.0
      )
    )
    fakeDao.insertPayment(
      PaymentLogEntity(
        id = 401,
        renterId = 201,
        renterName = "Meera",
        roomNumber = "101",
        amountPaid = 4000.0,
        paymentMode = "CASH",
        paymentDate = 1000L,
        paymentDateFormatted = "05 Nov 2026"
      )
    )
    fakeDao.insertExpense(
      ExpenseEntity(
        id = 501,
        notes = "Bulb",
        category = "Electrical",
        amount = 150.0,
        dateMs = 1000L,
        dateFormatted = "05 Nov 2026"
      )
    )
    fakeDao.insertPastRenter(
      PastRenterEntity(
        id = 601,
        roomNumber = "100",
        name = "Old Tenant",
        mobileNumber = "9111111111",
        aadharNumber = "1234",
        address = "Patna",
        startDate = "01 Jan 2026",
        endDate = "01 Oct 2026",
        endedDateMs = 1000L,
        totalRentIncludingElectricity = 36000.0
      )
    )

    assertTrue(fakeDao.roomExists(101))
    assertTrue(fakeDao.renterExists(201))
    assertTrue(fakeDao.billExists(301))
    assertTrue(fakeDao.paymentExists(401))
    assertTrue(fakeDao.expenseExists(501))
    assertTrue(fakeDao.pastRenterExists(601))

    fakeDao.deleteRoomById(101)
    fakeDao.deleteRenterById(201)
    fakeDao.deleteBillById(301)
    fakeDao.deletePaymentById(401)
    fakeDao.deleteExpenseById(501)
    fakeDao.deletePastRenterById(601)

    assertFalse(fakeDao.roomExists(101))
    assertFalse(fakeDao.renterExists(201))
    assertFalse(fakeDao.billExists(301))
    assertFalse(fakeDao.paymentExists(401))
    assertFalse(fakeDao.expenseExists(501))
    assertFalse(fakeDao.pastRenterExists(601))
  }

  @Test
  fun parseDate_returnsNullForInvalidOrBlank_andParsesEnglishAndHindiDates() {
    assertNull(com.example.util.RentBillingUtils.parseDate(""))
    assertNull(com.example.util.RentBillingUtils.parseDate("   "))
    assertNull(com.example.util.RentBillingUtils.parseDate("invalid-date"))
    assertNull(com.example.util.RentBillingUtils.parseDate("31 Feb 2026"))

    val enCal = com.example.util.RentBillingUtils.parseDate("15 Nov 2026")
    assertNotNull(enCal)
    assertEquals(2026, enCal?.get(java.util.Calendar.YEAR))
    assertEquals(java.util.Calendar.NOVEMBER, enCal?.get(java.util.Calendar.MONTH))
    assertEquals(15, enCal?.get(java.util.Calendar.DAY_OF_MONTH))

    val hiCal = com.example.util.RentBillingUtils.parseDate("18 मई 2026")
    assertNotNull(hiCal)
    assertEquals(2026, hiCal?.get(java.util.Calendar.YEAR))
    assertEquals(java.util.Calendar.MAY, hiCal?.get(java.util.Calendar.MONTH))
    assertEquals(18, hiCal?.get(java.util.Calendar.DAY_OF_MONTH))

    val devanagariCal = com.example.util.RentBillingUtils.parseDate("१८ मई २०२६")
    assertNotNull(devanagariCal)
    assertEquals(2026, devanagariCal?.get(java.util.Calendar.YEAR))
    assertEquals(java.util.Calendar.MAY, devanagariCal?.get(java.util.Calendar.MONTH))
    assertEquals(18, devanagariCal?.get(java.util.Calendar.DAY_OF_MONTH))

    val invalidMoveInRenter = RenterEntity(
      id = 77,
      fullName = "Test Renter",
      mobileNumber = "9000000001",
      roomNumber = "101",
      monthlyRent = 5000.0,
      moveInDate = "not-a-date",
      totalSecurityAgreed = 0.0,
      securityPaid = 0.0,
      securityPaidDate = "",
      status = "ACTIVE"
    )
    assertFalse(com.example.util.RentBillingUtils.isMonthCycleCompleted(invalidMoveInRenter, emptyList()))
  }

  @Test
  fun calculateAppNotifications_reportsRentDueWhenOpeningBalanceExistsWithNoBills() {
    val todayFormatted = java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.ENGLISH)
      .format(java.util.Date())
    val openingDueRenter = RenterEntity(
      id = 88,
      fullName = "Deepak",
      mobileNumber = "9876543219",
      roomNumber = "404",
      monthlyRent = 5000.0,
      moveInDate = todayFormatted,
      totalSecurityAgreed = 0.0,
      securityPaid = 0.0,
      securityPaidDate = todayFormatted,
      currentDueBalance = 3500.0,
      status = "ACTIVE"
    )

    val items = com.example.ui.components.calculateAppNotifications(
      renters = listOf(openingDueRenter),
      bills = emptyList()
    )

    assertEquals(1, items.size)
    assertEquals(com.example.ui.components.NotificationType.RENT_DUE, items[0].type)
    assertEquals(3500.0, items[0].amountDue, 0.01)
  }

  private class InMemoryRentDao : RentDao {
    val rooms = mutableListOf<RoomEntity>()
    val renters = mutableListOf<RenterEntity>()
    val bills = mutableListOf<BillEntity>()
    val payments = mutableListOf<PaymentLogEntity>()
    val expenses = mutableListOf<ExpenseEntity>()
    val pastRenters = mutableListOf<PastRenterEntity>()
    private var nextRoomId = 1
    private var nextRenterId = 1
    private var nextBillId = 1
    private var nextPaymentId = 1
    private var nextExpenseId = 1
    private var nextPastRenterId = 1

    override fun getAllRooms(): Flow<List<RoomEntity>> = flowOf(rooms)
    override suspend fun getAllRoomsList(): List<RoomEntity> = rooms.toList()
    override suspend fun getRoomById(roomId: Int): RoomEntity? = rooms.firstOrNull { it.id == roomId }
    override suspend fun getRoomByNumber(roomNumber: String): RoomEntity? =
      rooms.firstOrNull { it.roomNumber.trim().equals(roomNumber.trim(), ignoreCase = true) }
    override suspend fun insertRoom(room: RoomEntity): Long {
      val assignedId = if (room.id == 0) nextRoomId++ else room.id
      val saved = room.copy(id = assignedId)
      val idx = rooms.indexOfFirst { it.id == assignedId }
      if (idx >= 0) rooms[idx] = saved else rooms.add(saved)
      return assignedId.toLong()
    }
    override suspend fun updateRoom(room: RoomEntity) {
      val idx = rooms.indexOfFirst { it.id == room.id }
      if (idx >= 0) rooms[idx] = room
    }
    override suspend fun deleteRoom(room: RoomEntity) {
      rooms.removeAll { it.id == room.id }
    }
    override suspend fun roomExists(id: Int): Boolean = rooms.any { it.id == id }
    override suspend fun deleteRoomById(id: Int) {
      rooms.removeAll { it.id == id }
    }

    override fun getAllRenters(): Flow<List<RenterEntity>> = flowOf(renters)
    override suspend fun getAllRentersList(): List<RenterEntity> = renters.toList()
    override suspend fun getRenterById(renterId: Int): RenterEntity? = renters.firstOrNull { it.id == renterId }
    override suspend fun insertRenter(renter: RenterEntity): Long {
      val assignedId = if (renter.id == 0) nextRenterId++ else renter.id
      val saved = renter.copy(id = assignedId)
      val idx = renters.indexOfFirst { it.id == assignedId }
      if (idx >= 0) renters[idx] = saved else renters.add(saved)
      return assignedId.toLong()
    }
    override suspend fun updateRenter(renter: RenterEntity) {
      val idx = renters.indexOfFirst { it.id == renter.id }
      if (idx >= 0) renters[idx] = renter
    }
    override suspend fun deleteRenter(renter: RenterEntity) {
      renters.removeAll { it.id == renter.id }
    }
    override suspend fun renterExists(id: Int): Boolean = renters.any { it.id == id }
    override suspend fun deleteRenterById(id: Int) {
      renters.removeAll { it.id == id }
    }

    override fun getAllBills(): Flow<List<BillEntity>> = flowOf(bills)
    override suspend fun getAllBillsList(): List<BillEntity> = bills.toList()
    override fun getBillsForRenter(renterId: Int): Flow<List<BillEntity>> = flowOf(bills.filter { it.renterId == renterId })
    override suspend fun getBillsForRenterList(renterId: Int): List<BillEntity> = bills.filter { it.renterId == renterId }
    override suspend fun getUnpaidBillsForRenter(renterId: Int): List<BillEntity> = bills.filter { it.renterId == renterId && it.status != "PAID" }
    override suspend fun getLatestBillForRenter(renterId: Int): BillEntity? = bills.lastOrNull { it.renterId == renterId }
    override suspend fun getBillById(billId: Int): BillEntity? = bills.firstOrNull { it.id == billId }
    override suspend fun getBillBySubmissionId(submissionId: String): BillEntity? = bills.firstOrNull { it.submissionId == submissionId }
    override suspend fun insertBill(bill: BillEntity): Long {
      val assignedId = if (bill.id == 0) nextBillId++ else bill.id
      val saved = bill.copy(id = assignedId)
      val idx = bills.indexOfFirst { it.id == assignedId }
      if (idx >= 0) bills[idx] = saved else bills.add(saved)
      return assignedId.toLong()
    }
    override suspend fun updateBill(bill: BillEntity) {
      val idx = bills.indexOfFirst { it.id == bill.id }
      if (idx >= 0) bills[idx] = bill
    }
    override suspend fun deleteBillsForRenter(renterId: Int) {
      bills.removeAll { it.renterId == renterId }
    }
    override suspend fun billExists(id: Int): Boolean = bills.any { it.id == id }
    override suspend fun deleteBillById(id: Int) {
      bills.removeAll { it.id == id }
    }

    override fun getAllPayments(): Flow<List<PaymentLogEntity>> = flowOf(payments)
    override suspend fun getAllPaymentsList(): List<PaymentLogEntity> = payments.toList()
    override fun getPaymentsForRenter(renterId: Int): Flow<List<PaymentLogEntity>> =
      flowOf(payments.filter { it.renterId == renterId })
    override suspend fun getLatestPayment(): PaymentLogEntity? = payments.lastOrNull()
    override suspend fun insertPayment(payment: PaymentLogEntity): Long {
      val assignedId = if (payment.id == 0) nextPaymentId++ else payment.id
      val saved = payment.copy(id = assignedId)
      val idx = payments.indexOfFirst { it.id == assignedId }
      if (idx >= 0) payments[idx] = saved else payments.add(saved)
      return assignedId.toLong()
    }
    override suspend fun deletePaymentsForRenter(renterId: Int) {
      payments.removeAll { it.renterId == renterId }
    }
    override suspend fun paymentExists(id: Int): Boolean = payments.any { it.id == id }
    override suspend fun deletePaymentById(id: Int) {
      payments.removeAll { it.id == id }
    }

    override fun getAllExpenses(): Flow<List<ExpenseEntity>> = flowOf(expenses)
    override suspend fun getAllExpensesList(): List<ExpenseEntity> = expenses.toList()
    override suspend fun insertExpense(expense: ExpenseEntity): Long {
      val assignedId = if (expense.id == 0) nextExpenseId++ else expense.id
      val saved = expense.copy(id = assignedId)
      val idx = expenses.indexOfFirst { it.id == assignedId }
      if (idx >= 0) expenses[idx] = saved else expenses.add(saved)
      return assignedId.toLong()
    }
    override suspend fun deleteExpense(expense: ExpenseEntity) {
      expenses.removeAll { it.id == expense.id }
    }
    override suspend fun expenseExists(id: Int): Boolean = expenses.any { it.id == id }
    override suspend fun deleteExpenseById(id: Int) {
      expenses.removeAll { it.id == id }
    }

    override fun getAllPastRenters(): Flow<List<PastRenterEntity>> = flowOf(pastRenters)
    override suspend fun getAllPastRentersList(): List<PastRenterEntity> = pastRenters.toList()
    override suspend fun insertPastRenter(pastRenter: PastRenterEntity): Long {
      val assignedId = if (pastRenter.id == 0) nextPastRenterId++ else pastRenter.id
      val saved = pastRenter.copy(id = assignedId)
      val idx = pastRenters.indexOfFirst { it.id == assignedId }
      if (idx >= 0) pastRenters[idx] = saved else pastRenters.add(saved)
      return assignedId.toLong()
    }
    override suspend fun deletePastRenter(pastRenter: PastRenterEntity) {
      pastRenters.removeAll { it.id == pastRenter.id }
    }
    override suspend fun pastRenterExists(id: Int): Boolean = pastRenters.any { it.id == id }
    override suspend fun deletePastRenterById(id: Int) {
      pastRenters.removeAll { it.id == id }
    }
    override suspend fun deleteAllPastRenters() {
      pastRenters.clear()
    }
    override suspend fun deleteAllRooms() {
      rooms.clear()
    }
    override suspend fun deleteAllRenters() {
      renters.clear()
    }
    override suspend fun deleteAllBills() {
      bills.clear()
    }
    override suspend fun deleteAllPayments() {
      payments.clear()
    }
    override suspend fun deleteAllExpenses() {
      expenses.clear()
    }
  }
}
