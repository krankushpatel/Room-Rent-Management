package com.example.util

import android.content.Context
import com.example.data.model.*
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.*
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Native Android OpenXML (.xlsx) multi-sheet generator.
 * Creates real Microsoft Excel workbooks with multiple tabs/sheets:
 * 1. "Overall Summary" - Dashboard, all renters master table, overall financial overview.
 * 2. Dedicated individual sheet per active renter (e.g. "101 - Rahul") with complete ledger, bills, and payments.
 * 3. "Deleted Renters" - Archive of past / vacated tenants.
 */
object ExcelWorkbookGenerator {

    private val fileDateFormat = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ENGLISH)
    private val displayDateFormat = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH)

    private fun xmlEscape(value: Any?): String {
        if (value == null) return ""
        val str = value.toString()
        val sb = StringBuilder(str.length)
        for (ch in str) {
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&apos;")
                else -> {
                    // Control characters below 0x20 except tab, CR, LF are invalid in XML
                    if (ch.code < 0x20 && ch != '\t' && ch != '\r' && ch != '\n') {
                        // ignore or replace
                    } else {
                        sb.append(ch)
                    }
                }
            }
        }
        return sb.toString()
    }

    private fun getColumnLetter(colIndex: Int): String {
        var num = colIndex
        var colName = ""
        while (num > 0) {
            val rem = (num - 1) % 26
            colName = (('A'.code + rem).toChar()) + colName
            num = (num - 1) / 26
        }
        return colName
    }

    private fun sanitizeSheetName(raw: String, existingNames: MutableSet<String>): String {
        var clean = raw.replace(Regex("""[\\/?*\[\]:]"""), "-").trim()
        if (clean.length > 28) clean = clean.substring(0, 28).trim()
        if (clean.isBlank()) clean = "Renter"
        var candidate = clean
        var counter = 2
        while (existingNames.contains(candidate.lowercase())) {
            candidate = "${clean.take(25)}_$counter"
            counter++
        }
        existingNames.add(candidate.lowercase())
        return candidate
    }

    /**
     * Builds and exports the multi-sheet .xlsx workbook.
     */
    fun createMultiSheetWorkbook(
        context: Context,
        landlordName: String,
        renters: List<RenterEntity>,
        rooms: List<RoomEntity>,
        bills: List<BillEntity>,
        payments: List<PaymentLogEntity>,
        expenses: List<ExpenseEntity>,
        pastRenters: List<PastRenterEntity>
    ): File {
        val now = Date()
        val timestamp = fileDateFormat.format(now)
        val exportDir = File(context.cacheDir, "exports")
        if (!exportDir.exists()) exportDir.mkdirs()

        val filename = "RentManager_MultiSheet_${timestamp}.xlsx"
        val outputFile = File(exportDir, filename)

        val activeRenters = renters.filter { it.status == "ACTIVE" }

        // Define sheet names
        data class SheetMeta(val id: Int, val name: String, val xmlFileName: String)
        val sheetList = mutableListOf<SheetMeta>()
        val existingNames = mutableSetOf<String>()

        var sheetCounter = 1
        // 1. Overall Summary Sheet
        val summarySheetName = sanitizeSheetName("Overall Summary", existingNames)
        sheetList.add(SheetMeta(sheetCounter, summarySheetName, "sheet${sheetCounter}.xml"))
        sheetCounter++

        // 2. Individual Renter Sheets
        activeRenters.forEach { r ->
            val rawName = if (r.roomNumber.isNotBlank()) "${r.roomNumber}-${r.fullName}" else r.fullName
            val name = sanitizeSheetName(rawName, existingNames)
            sheetList.add(SheetMeta(sheetCounter, name, "sheet${sheetCounter}.xml"))
            sheetCounter++
        }

        // 3. Deleted / Past Renters Sheet
        val pastSheetName = sanitizeSheetName("Deleted Renters", existingNames)
        sheetList.add(SheetMeta(sheetCounter, pastSheetName, "sheet${sheetCounter}.xml"))

        FileOutputStream(outputFile).use { fos ->
            ZipOutputStream(fos).use { zos ->
                // Write [Content_Types].xml
                writeZipEntry(zos, "[Content_Types].xml", buildContentTypesXml(sheetList))

                // Write _rels/.rels
                writeZipEntry(zos, "_rels/.rels", buildRootRelsXml())

                // Write xl/_rels/workbook.xml.rels
                writeZipEntry(zos, "xl/_rels/workbook.xml.rels", buildWorkbookRelsXml(sheetList))

                // Write xl/workbook.xml
                writeZipEntry(zos, "xl/workbook.xml", buildWorkbookXml(sheetList))

                // Write xl/styles.xml
                writeZipEntry(zos, "xl/styles.xml", buildStylesXml())

                // Write Sheet 1: Overall Summary
                val summaryXml = buildOverallSummarySheetXml(
                    landlordName = landlordName,
                    reportDate = displayDateFormat.format(now),
                    renters = renters,
                    rooms = rooms,
                    bills = bills,
                    payments = payments,
                    expenses = expenses,
                    pastRenters = pastRenters
                )
                writeZipEntry(zos, "xl/worksheets/sheet1.xml", summaryXml)

                // Write Sheet 2..N: Individual Renter Sheets
                activeRenters.forEachIndexed { index, r ->
                    val sheetIndex = index + 2
                    val renterBills = bills.filter { it.renterId == r.id }.sortedByDescending { it.createdDate }
                    val renterPayments = payments.filter { it.renterId == r.id }.sortedByDescending { it.paymentDate }
                    val renterXml = buildIndividualRenterSheetXml(r, renterBills, renterPayments)
                    writeZipEntry(zos, "xl/worksheets/sheet${sheetIndex}.xml", renterXml)
                }

                // Write Last Sheet: Deleted Renters
                val lastSheetIndex = sheetList.last().id
                val pastXml = buildPastRentersSheetXml(pastRenters)
                writeZipEntry(zos, "xl/worksheets/sheet${lastSheetIndex}.xml", pastXml)
            }
        }

        return outputFile
    }

    private fun writeZipEntry(zos: ZipOutputStream, path: String, content: String) {
        val entry = ZipEntry(path)
        zos.putNextEntry(entry)
        val bytes = content.toByteArray(StandardCharsets.UTF_8)
        zos.write(bytes, 0, bytes.size)
        zos.closeEntry()
    }

    private fun buildContentTypesXml(sheets: List<Any>): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        sb.append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        sb.append("""<Default Extension="xml" ContentType="application/xml"/>""")
        sb.append("""<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""")
        sb.append("""<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""")
        sheets.forEachIndexed { i, _ ->
            sb.append("""<Override PartName="/xl/worksheets/sheet${i + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""")
        }
        sb.append("""</Types>""")
        return sb.toString()
    }

    private fun buildRootRelsXml(): String {
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""
    }

    private fun buildWorkbookRelsXml(sheets: List<Any>): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        sb.append("""<Relationship Id="rIdStyles" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""")
        sheets.forEachIndexed { i, _ ->
            val rId = "rId${i + 1}"
            sb.append("""<Relationship Id="$rId" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${i + 1}.xml"/>""")
        }
        sb.append("""</Relationships>""")
        return sb.toString()
    }

    private fun buildWorkbookXml(sheets: List<* /* SheetMeta */>): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
        sb.append("""<sheets>""")
        sheets.forEachIndexed { i, s ->
            val meta = s as? Any
            val id = i + 1
            // Use reflection or standard property
            val name = try {
                s?.javaClass?.getMethod("getName")?.invoke(s)?.toString() ?: "Sheet$id"
            } catch (e: Exception) {
                "Sheet$id"
            }
            sb.append("""<sheet name="${xmlEscape(name)}" sheetId="$id" r:id="rId$id"/>""")
        }
        sb.append("""</sheets>""")
        sb.append("""</workbook>""")
        return sb.toString()
    }

    /**
     * Styles configuration:
     * Style 0: Normal regular
     * Style 1: Bold regular
     * Style 2: Title Large (Navy Blue)
     * Style 3: Table Header (Navy Blue fill, White bold text, centered, bordered)
     * Style 4: Subheader / Section bar (Light blue fill, bold, bordered)
     * Style 5: Regular data cell (bordered)
     * Style 6: Number / Currency cell (bordered, right aligned)
     * Style 7: Alert cell / Dues highlight (Light red fill, red text, bold, bordered)
     * Style 8: Success cell / Paid highlight (Light green fill, green text, bold, bordered)
     */
    private fun buildStylesXml(): String {
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="6">
    <font><sz val="11"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><name val="Calibri"/></font>
    <font><b/><sz val="15"/><color rgb="FF1E3A8A"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FF991B1B"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FF166534"/><name val="Calibri"/></font>
  </fonts>
  <fills count="7">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF1E3A8A"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFDBEAFE"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFFEE2E2"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFDCFCE7"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFF8FAFC"/></patternFill></fill>
  </fills>
  <borders count="2">
    <border><left/><right/><top/><bottom/><diagonal/></border>
    <border>
      <left style="thin"><color rgb="FFCBD5E1"/></left>
      <right style="thin"><color rgb="FFCBD5E1"/></right>
      <top style="thin"><color rgb="FFCBD5E1"/></top>
      <bottom style="thin"><color rgb="FFCBD5E1"/></bottom>
    </border>
  </borders>
  <cellStyleXfs count="1">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0"/>
  </cellStyleXfs>
  <cellXfs count="9">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/>
    <xf numFmtId="0" fontId="2" fillId="0" borderId="0" xfId="0" applyFont="1"/>
    <xf numFmtId="0" fontId="3" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
    <xf numFmtId="0" fontId="1" fillId="3" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1"/>
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1"/>
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1" applyAlignment="1"><alignment horizontal="right"/></xf>
    <xf numFmtId="0" fontId="4" fillId="4" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center"/></xf>
    <xf numFmtId="0" fontId="5" fillId="5" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center"/></xf>
  </cellXfs>
</styleSheet>"""
    }

    /**
     * Helper to assemble sheet XML with clean columns and rows.
     */
    private class SheetBuilder {
        private val rows = mutableListOf<String>()
        private var currentRow = 1
        private val colWidths = mutableListOf<Pair<Int, Double>>()

        fun setColumnWidths(vararg widths: Double) {
            widths.forEachIndexed { index, w ->
                colWidths.add(Pair(index + 1, w))
            }
        }

        fun addBlankRow() {
            currentRow++
        }

        fun addRow(vararg cells: Pair<Any?, Int>) { // Pair(value, styleId)
            val rowXml = StringBuilder()
            rowXml.append("""<row r="$currentRow">""")
            cells.forEachIndexed { colIdx, cellPair ->
                val colLetter = getColumnLetter(colIdx + 1)
                val cellRef = "$colLetter$currentRow"
                val value = cellPair.first
                val style = cellPair.second

                if (value != null) {
                    when (value) {
                        is Number -> {
                            val styleAttr = if (style > 0) """ s="$style"""" else ""
                            rowXml.append("""<c r="$cellRef"$styleAttr><v>$value</v></c>""")
                        }
                        else -> {
                            val str = xmlEscape(value.toString())
                            val styleAttr = if (style > 0) """ s="$style"""" else ""
                            rowXml.append("""<c r="$cellRef"$styleAttr t="inlineStr"><is><t>$str</t></is></c>""")
                        }
                    }
                }
            }
            rowXml.append("</row>")
            rows.add(rowXml.toString())
            currentRow++
        }

        fun build(): String {
            val sb = StringBuilder()
            sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")

            if (colWidths.isNotEmpty()) {
                sb.append("<cols>")
                colWidths.forEach { (col, width) ->
                    sb.append("""<col min="$col" max="$col" width="$width" customWidth="1"/>""")
                }
                sb.append("</cols>")
            }

            sb.append("<sheetData>")
            rows.forEach { sb.append(it) }
            sb.append("</sheetData>")
            sb.append("</worksheet>")
            return sb.toString()
        }
    }

    /**
     * Sheet 1: Overall Summary Sheet
     */
    private fun buildOverallSummarySheetXml(
        landlordName: String,
        reportDate: String,
        renters: List<RenterEntity>,
        rooms: List<RoomEntity>,
        bills: List<BillEntity>,
        payments: List<PaymentLogEntity>,
        expenses: List<ExpenseEntity>,
        pastRenters: List<PastRenterEntity>
    ): String {
        val b = SheetBuilder()
        b.setColumnWidths(8.0, 16.0, 26.0, 16.0, 16.0, 16.0, 16.0, 16.0, 16.0, 16.0, 16.0, 16.0)

        // Title
        b.addRow("🏢 PROPERTY RENT & FINANCIAL MASTER DASHBOARD" to 2)
        b.addRow("Landlord / Owner: ${landlordName.ifBlank { "Property Owner" }}" to 1, "Report Date: $reportDate" to 0)
        b.addBlankRow()

        val activeRenters = renters.filter { it.status == "ACTIVE" }
        val totalRooms = maxOf(rooms.size, renters.map { it.roomNumber.trim() }.filter { it.isNotBlank() }.distinct().size)
        val occupiedRooms = activeRenters.map { it.roomNumber.trim() }.filter { it.isNotBlank() }.distinct().size
        val vacantRooms = maxOf(0, totalRooms - occupiedRooms)
        val totalCollected = payments.sumOf { it.amountPaid }
        val totalDues = activeRenters.sumOf { it.currentDueBalance }
        val totalExpenses = expenses.sumOf { it.amount }
        val netRevenue = totalCollected - totalExpenses

        // KPI Box
        b.addRow("PROPERTY OVERVIEW & KEY FINANCIAL STATS" to 4)
        b.addRow("Total Rooms" to 1, totalRooms to 6, "Active Tenants" to 1, activeRenters.size to 6)
        b.addRow("Occupied Rooms" to 1, occupiedRooms to 6, "Vacant Rooms" to 1, vacantRooms to 6)
        b.addRow("Total Rent Collected (₹)" to 1, totalCollected to 6, "Total Current Dues / Bakaya (₹)" to 1, totalDues to 7)
        b.addRow("Maintenance Expenses (₹)" to 1, totalExpenses to 6, "Net In Hand / Profit (₹)" to 1, netRevenue to 8)
        b.addBlankRow()

        // Active Renters Table
        b.addRow("👥 ACTIVE RENTERS MASTER DIRECTORY" to 4)
        b.addRow(
            "S.No" to 3,
            "Room No" to 3,
            "Renter Name" to 3,
            "Mobile Number" to 3,
            "Move-In Date" to 3,
            "Monthly Rent (₹)" to 3,
            "Security Agreed (₹)" to 3,
            "Security Paid (₹)" to 3,
            "Electric Rate (₹/u)" to 3,
            "Water Bill (₹)" to 3,
            "Current Due (₹)" to 3,
            "Status" to 3
        )

        if (activeRenters.isEmpty()) {
            b.addRow("-" to 5, "No active renters found" to 5)
        } else {
            activeRenters.forEachIndexed { i, r ->
                val dueStyle = if (r.currentDueBalance > 0) 7 else 5
                b.addRow(
                    (i + 1) to 5,
                    r.roomNumber to 5,
                    r.fullName to 5,
                    r.mobileNumber to 5,
                    r.moveInDate to 5,
                    r.monthlyRent to 6,
                    r.totalSecurityAgreed to 6,
                    r.securityPaid to 6,
                    r.electricityUnitRate to 6,
                    r.fixedWaterCharge to 6,
                    r.currentDueBalance to dueStyle,
                    r.status to 5
                )
            }
        }

        b.addBlankRow()
        b.addRow("💡 Note: For detailed monthly utility readings and payment receipts, click each renter's tab below!" to 1)

        return b.build()
    }

    /**
     * Sheet 2..N: Dedicated Individual Renter Sheet
     */
    private fun buildIndividualRenterSheetXml(
        renter: RenterEntity,
        bills: List<BillEntity>,
        payments: List<PaymentLogEntity>
    ): String {
        val b = SheetBuilder()
        b.setColumnWidths(8.0, 16.0, 24.0, 16.0, 16.0, 14.0, 14.0, 16.0, 14.0, 16.0, 16.0, 16.0, 16.0)

        // Renter Header
        b.addRow("👤 RENTER ACCOUNT STATEMENT: ${renter.fullName} (Room ${renter.roomNumber})" to 2)
        b.addBlankRow()

        // Profile Details Card
        b.addRow("TENANT & LEASE INFORMATION" to 4)
        b.addRow("Tenant Name" to 1, renter.fullName to 5, "Room Number" to 1, renter.roomNumber to 5)
        b.addRow("Mobile Number" to 1, renter.mobileNumber to 5, "Move-In Date" to 1, renter.moveInDate to 5)
        b.addRow("Monthly Rent (₹)" to 1, renter.monthlyRent to 6, "Rent Cycle Type" to 1, renter.rentCycleType to 5)
        b.addRow("Security Deposit Agreed (₹)" to 1, renter.totalSecurityAgreed to 6, "Security Paid (₹)" to 1, renter.securityPaid to 6)
        b.addRow("Electricity Unit Rate (₹)" to 1, renter.electricityUnitRate to 6, "Fixed Water Charge (₹)" to 1, renter.fixedWaterCharge to 6)

        val dueStyle = if (renter.currentDueBalance > 0) 7 else 8
        val dueText = if (renter.currentDueBalance > 0) "₹${renter.currentDueBalance} (PENDING DUES)" else "CLEAR (NO DUES)"
        b.addRow("CURRENT ACCOUNT BALANCE" to 1, dueText to dueStyle)
        b.addBlankRow()

        // Section 1: Bills & Utility History
        b.addRow("📑 MONTH-WISE BILLS & ELECTRICITY CONSUMPTION" to 4)
        b.addRow(
            "Bill ID" to 3,
            "Month / Period" to 3,
            "Rent (₹)" to 3,
            "Prev Meter" to 3,
            "Curr Meter" to 3,
            "Units" to 3,
            "Power Cost (₹)" to 3,
            "Water (₹)" to 3,
            "Other (₹)" to 3,
            "Prev Due (₹)" to 3,
            "Total Bill (₹)" to 3,
            "Paid (₹)" to 3,
            "Status" to 3
        )

        if (bills.isEmpty()) {
            b.addRow("-" to 5, "No bills generated yet for this tenant" to 5)
        } else {
            bills.forEach { bill ->
                val statusStyle = when (bill.status) {
                    "PAID" -> 8
                    "PARTIALLY_PAID" -> 7
                    else -> 7
                }
                b.addRow(
                    "#${bill.id}" to 5,
                    "${bill.billMonthYear} (${bill.billingPeriod})" to 5,
                    bill.rentAmount to 6,
                    bill.previousElectricityMeter to 6,
                    bill.currentElectricityMeter to 6,
                    bill.electricityUnits to 6,
                    bill.electricityCost to 6,
                    bill.waterCharge to 6,
                    bill.otherCharge to 6,
                    bill.previousDueAmount to 6,
                    bill.totalBillAmount to 6,
                    bill.paidAmount to 6,
                    bill.status to statusStyle
                )
            }
        }
        b.addBlankRow()

        // Section 2: Payments History
        b.addRow("💰 PAYMENT RECEIPTS & TRANSACTIONS" to 4)
        b.addRow(
            "Payment ID" to 3,
            "Date & Time" to 3,
            "Amount Paid (₹)" to 3,
            "Payment Mode" to 3,
            "UTR / Ref No" to 3,
            "Linked Bill" to 3,
            "Remarks / Notes" to 3
        )

        if (payments.isEmpty()) {
            b.addRow("-" to 5, "No payments recorded yet for this tenant" to 5)
        } else {
            payments.forEach { pay ->
                b.addRow(
                    "#${pay.id}" to 5,
                    pay.paymentDateFormatted to 5,
                    pay.amountPaid to 6,
                    pay.paymentMode to 5,
                    pay.transactionRef.ifBlank { "-" } to 5,
                    (pay.billId?.let { "#$it" } ?: "-") to 5,
                    pay.remarks to 5
                )
            }
        }
        b.addBlankRow()

        // Lifetime totals for this tenant
        val totalBilled = bills.sumOf { it.totalBillAmount }
        val totalPaid = payments.sumOf { it.amountPaid }
        b.addRow("ACCOUNT LIFETIME SUMMARY" to 4)
        b.addRow("Total Billed Amount (₹)" to 1, totalBilled to 6)
        b.addRow("Total Payments Received (₹)" to 1, totalPaid to 6)
        b.addRow("Net Outstanding Balance (₹)" to 1, renter.currentDueBalance to dueStyle)

        return b.build()
    }

    /**
     * Last Sheet: Deleted / Past Renters
     */
    private fun buildPastRentersSheetXml(pastRenters: List<PastRenterEntity>): String {
        val b = SheetBuilder()
        b.setColumnWidths(8.0, 16.0, 24.0, 16.0, 18.0, 16.0, 16.0, 18.0, 30.0)

        b.addRow("📦 PAST / VACATED TENANTS ARCHIVE (भूतपूर्व किराएदार)" to 2)
        b.addRow("This sheet preserves the historical records of tenants who have vacated rooms." to 1)
        b.addBlankRow()

        b.addRow(
            "S.No" to 3,
            "Room No" to 3,
            "Renter Name" to 3,
            "Mobile Number" to 3,
            "Aadhar Number" to 3,
            "Move-In Date" to 3,
            "Vacate Date" to 3,
            "Final Rent/Settle (₹)" to 3,
            "Permanent Address" to 3
        )

        if (pastRenters.isEmpty()) {
            b.addRow("-" to 5, "No past / vacated tenants recorded" to 5)
        } else {
            pastRenters.forEachIndexed { i, pt ->
                b.addRow(
                    (i + 1) to 5,
                    pt.roomNumber to 5,
                    pt.name to 5,
                    pt.mobileNumber to 5,
                    pt.aadharNumber to 5,
                    pt.startDate to 5,
                    pt.endDate to 5,
                    pt.totalRentIncludingElectricity to 6,
                    pt.address to 5
                )
            }
        }

        return b.build()
    }
}
