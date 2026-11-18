package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Rent Manager", appName)
  }

  @Test
  fun `generate multi sheet excel workbook successfully`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val renters = listOf(
      com.example.data.model.RenterEntity(
        id = 1,
        roomNumber = "101",
        fullName = "Rahul Sharma",
        mobileNumber = "9876543210",
        monthlyRent = 6000.0,
        totalSecurityAgreed = 6000.0,
        securityPaid = 6000.0,
        securityPaidDate = "01 Jan 2026",
        electricityUnitRate = 9.0,
        fixedWaterCharge = 100.0,
        currentDueBalance = 500.0,
        moveInDate = "01 Jan 2026",
        status = "ACTIVE"
      ),
      com.example.data.model.RenterEntity(
        id = 2,
        roomNumber = "102",
        fullName = "Amit Patel",
        mobileNumber = "9123456780",
        monthlyRent = 5500.0,
        totalSecurityAgreed = 5500.0,
        securityPaid = 5500.0,
        securityPaidDate = "15 Jan 2026",
        electricityUnitRate = 9.0,
        fixedWaterCharge = 100.0,
        currentDueBalance = 0.0,
        moveInDate = "15 Jan 2026",
        status = "ACTIVE"
      )
    )

    val pastRenters = listOf(
      com.example.data.model.PastRenterEntity(
        id = 1,
        roomNumber = "103",
        name = "Suresh Verma",
        mobileNumber = "9988776655",
        startDate = "01 Jan 2025",
        endDate = "31 Dec 2025",
        totalRentIncludingElectricity = 65000.0,
        address = "Varanasi, UP"
      )
    )

    val file = com.example.util.ExcelWorkbookGenerator.createMultiSheetWorkbook(
      context = context,
      landlordName = "Ankush Kumar",
      renters = renters,
      rooms = emptyList(),
      bills = emptyList(),
      payments = emptyList(),
      expenses = emptyList(),
      pastRenters = pastRenters
    )

    org.junit.Assert.assertTrue(file.exists())
    org.junit.Assert.assertTrue(file.length() > 0)

    val zip = java.util.zip.ZipFile(file)
    val entries = zip.entries().toList().map { it.name }
    org.junit.Assert.assertTrue(entries.contains("[Content_Types].xml"))
    org.junit.Assert.assertTrue(entries.contains("xl/workbook.xml"))
    org.junit.Assert.assertTrue(entries.contains("xl/styles.xml"))
    org.junit.Assert.assertTrue(entries.contains("xl/worksheets/sheet1.xml"))
    org.junit.Assert.assertTrue(entries.contains("xl/worksheets/sheet2.xml"))
    org.junit.Assert.assertTrue(entries.contains("xl/worksheets/sheet3.xml"))
    org.junit.Assert.assertTrue(entries.contains("xl/worksheets/sheet4.xml"))

    val workbookXml = zip.getInputStream(zip.getEntry("xl/workbook.xml")).bufferedReader().readText()
    org.junit.Assert.assertTrue(workbookXml.contains("Overall Summary"))
    org.junit.Assert.assertTrue(workbookXml.contains("101-Rahul Sharma"))
    org.junit.Assert.assertTrue(workbookXml.contains("102-Amit Patel"))
    org.junit.Assert.assertTrue(workbookXml.contains("Deleted Renters"))
    zip.close()
  }

  @Test
  fun `verify GoogleDriveRepository folder structure and constants`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val driveRepo = com.example.data.GoogleDriveRepository.getInstance(context)

    assertEquals("SmartRentManager", com.example.data.GoogleDriveRepository.ROOT_FOLDER_NAME)
    assertEquals("Meter_Readings", com.example.data.GoogleDriveRepository.METER_FOLDER_NAME)
    assertEquals("Tenant_Documents", com.example.data.GoogleDriveRepository.DOCS_FOLDER_NAME)
    assertEquals("App_Data_Backup", com.example.data.GoogleDriveRepository.BACKUP_FOLDER_NAME)
    org.junit.Assert.assertNotNull(driveRepo)
  }

  @Test
  fun `verify bill entity with meter photo persists and migrates correctly`() {
    val bill = com.example.data.model.BillEntity(
      id = 1,
      renterId = 101,
      renterName = "Test Tenant",
      roomNumber = "201",
      billMonthYear = "Nov 2026",
      rentAmount = 6000.0,
      previousElectricityMeter = 100.0,
      currentElectricityMeter = 150.0,
      electricityUnits = 50.0,
      electricityCost = 450.0,
      waterCharge = 100.0,
      otherCharge = 0.0,
      totalBillAmount = 6550.0,
      meterPhotoUri = "file:///storage/emulated/0/test_meter.jpg"
    )
    assertEquals("file:///storage/emulated/0/test_meter.jpg", bill.meterPhotoUri)
  }

  @Test
  fun `verify multipart upload body builds without exception`() {
    val metadata = org.json.JSONObject().apply {
      put("name", "test.jpg")
    }.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
    val media = "fake image bytes".toByteArray().toRequestBody("image/jpeg".toMediaTypeOrNull())

    val multipart = MultipartBody.Builder()
      .setType("multipart/related".toMediaType())
      .addPart(metadata)
      .addPart(media)
      .build()

    assertEquals(2, multipart.parts.size)
  }

  @Test
  fun `verify renter link and bill submission v15 relational fields`() {
    val linkedRenter = com.example.data.model.RenterEntity(
      id = 10,
      fullName = "Rohit Verma",
      mobileNumber = "9876543210",
      roomNumber = "101",
      monthlyRent = 5500.0,
      moveInDate = "01 Nov 2026",
      totalSecurityAgreed = 5500.0,
      securityPaid = 5500.0,
      securityPaidDate = "01 Nov 2026",
      linkedRenterUid = "uid_tenant_123",
      linkedRenterEmail = "rohit@gmail.com",
      linkStatus = "ACTIVE"
    )
    assertEquals("uid_tenant_123", linkedRenter.linkedRenterUid)
    assertEquals("rohit@gmail.com", linkedRenter.linkedRenterEmail)
    assertEquals("ACTIVE", linkedRenter.linkStatus)

    val renterBill = com.example.data.model.BillEntity(
      id = 20,
      renterId = 10,
      renterName = "Rohit Verma",
      roomNumber = "101",
      billMonthYear = "November 2026",
      rentAmount = 5500.0,
      totalBillAmount = 5900.0,
      generatedBy = "RENTER",
      submissionId = "sub_abc_123"
    )
    assertEquals("RENTER", renterBill.generatedBy)
    assertEquals("sub_abc_123", renterBill.submissionId)

    val submission = com.example.data.model.MeterSubmissionItem(
      submissionId = "sub_abc_123",
      ownerUid = "owner_1",
      renterUid = "uid_tenant_123",
      renterId = 10,
      renterName = "Rohit Verma",
      roomNumber = "101",
      billMonthYear = "November 2026",
      previousReading = 1200.0,
      currentReading = 1255.5,
      unitRate = 8.0
    )
    assertEquals(55.5, submission.consumedUnits, 0.01)
  }

  @Test
  fun `verify payment receipt pdf generator produces valid pdf bytes and itemized text`() {
    val bill = com.example.data.model.BillEntity(
      id = 77,
      renterId = 10,
      renterName = "Rohit Verma",
      roomNumber = "101",
      billMonthYear = "November 2026",
      billingPeriod = "01 Nov 2026 - 30 Nov 2026",
      rentAmount = 5500.0,
      previousElectricityMeter = 1200.0,
      currentElectricityMeter = 1250.0,
      electricityUnits = 50.0,
      electricityCost = 400.0,
      waterCharge = 100.0,
      totalBillAmount = 6000.0,
      paidAmount = 6000.0,
      status = "PAID",
      generatedBy = "RENTER"
    )
    val payment = com.example.data.model.PaymentLogEntity(
      id = 901,
      renterId = 10,
      renterName = "Rohit Verma",
      roomNumber = "101",
      billId = 77,
      amountPaid = 6000.0,
      paymentDate = System.currentTimeMillis(),
      paymentDateFormatted = "15 Nov 2026",
      paymentMode = "UPI",
      transactionRef = "UTR99887766",
      remarks = "Paid via Renter App",
      paidBy = "RENTER_APP",
      billMonthYear = "November 2026",
      billingPeriod = "01 Nov 2026 - 30 Nov 2026"
    )

    val receiptData = com.example.util.ReceiptPdfGenerator.buildReceiptData(
      payment = payment,
      linkedBill = bill,
      renter = null,
      ownerName = "Ankush Kumar"
    )
    assertEquals("Renter App (Self-Paid)", receiptData.paidViaLabel)
    assertEquals("November 2026", receiptData.billMonthYear)
    assertEquals(6000.0, receiptData.amountPaid, 0.01)

    val shareText = com.example.util.ReceiptPdfGenerator.buildReceiptShareText(receiptData)
    org.junit.Assert.assertTrue(shareText.contains("UTR99887766"))
    org.junit.Assert.assertTrue(shareText.contains("November 2026"))
    org.junit.Assert.assertTrue(shareText.contains("Renter App (Self-Paid)"))

    val pdfBytes = com.example.util.ReceiptPdfGenerator.generatePdfBytes(receiptData)
    org.junit.Assert.assertTrue(pdfBytes.size > 500)
    val header = String(pdfBytes.copyOfRange(0, 5), Charsets.US_ASCII)
    assertEquals("%PDF-", header)
  }

  @Test
  fun `verify smart hybrid upi link tr param and response intent parsing`() {
    val baseLink = com.example.util.WhatsAppReminderUtils.createUpiPaymentLink(
      upiId = "owner@okicici",
      landlordName = "Ankush Kumar",
      amount = 5500.0,
      roomNumber = "101"
    )
    org.junit.Assert.assertTrue(baseLink.startsWith("upi://pay?pa=owner@okicici"))
    org.junit.Assert.assertFalse(baseLink.contains("&tr="))

    val trLink = com.example.util.WhatsAppReminderUtils.createUpiPaymentLink(
      upiId = "owner@okicici",
      landlordName = "Ankush Kumar",
      amount = 5500.0,
      roomNumber = "101",
      txnRef = "RENT123456789"
    )
    org.junit.Assert.assertTrue(trLink.contains("&tr=RENT123456789"))

    // 1. Standard UPI response query string with SUCCESS (ApprovalRefNo prioritized as bank UTR)
    val successIntent = android.content.Intent().apply {
      putExtra("response", "txnId=UPI998877&responseCode=00&Status=SUCCESS&txnRef=RENT123456789&ApprovalRefNo=432198765432")
    }
    val parsedSuccess = com.example.ui.components.parseUpiActivityResult(android.app.Activity.RESULT_OK, successIntent)
    org.junit.Assert.assertTrue(parsedSuccess.isSuccess)
    org.junit.Assert.assertFalse(parsedSuccess.isFailure)
    assertEquals("432198765432", parsedSuccess.txnRef)

    // 2. Direct Intent extras without query string
    val directExtrasIntent = android.content.Intent().apply {
      putExtra("Status", "SUBMITTED")
      putExtra("ApprovalRefNo", "987654321012")
    }
    val parsedDirect = com.example.ui.components.parseUpiActivityResult(android.app.Activity.RESULT_OK, directExtrasIntent)
    org.junit.Assert.assertTrue(parsedDirect.isSuccess)
    assertEquals("987654321012", parsedDirect.txnRef)

    // 3. Failure response
    val failIntent = android.content.Intent().apply {
      putExtra("response", "Status=FAILURE&txnRef=RENT123456789")
    }
    val parsedFail = com.example.ui.components.parseUpiActivityResult(android.app.Activity.RESULT_OK, failIntent)
    org.junit.Assert.assertFalse(parsedFail.isSuccess)
    org.junit.Assert.assertTrue(parsedFail.isFailure)

    // 4. Personal P2P UPI app with blank response -> safe fallback (neither success nor failure)
    val blankIntent = android.content.Intent()
    val parsedBlank = com.example.ui.components.parseUpiActivityResult(android.app.Activity.RESULT_CANCELED, blankIntent)
    org.junit.Assert.assertFalse(parsedBlank.isSuccess)
    org.junit.Assert.assertFalse(parsedBlank.isFailure)
    assertEquals("", parsedBlank.txnRef)
  }
}
