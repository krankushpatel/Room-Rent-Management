package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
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
}
