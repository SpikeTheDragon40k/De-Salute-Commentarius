package dev.spike.desalute.export

import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.spike.desalute.data.Entry
import dev.spike.desalute.data.EntryWithReadings
import dev.spike.desalute.data.GlucoseContext
import dev.spike.desalute.data.GlucoseReading
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PdfReportWriterTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val zone = ZoneId.of("Europe/Rome")
    private val today = LocalDate.parse("2026-11-27")

    private fun entries(n: Int) = (0 until n).map { i ->
        val day = today.minusWeeks((n - i).toLong())
        EntryWithReadings(
            Entry(
                measuredAt = day.atTime(8, 0).atZone(zone).toInstant().toEpochMilli(),
                zoneId = zone.id, systolic = 120 + i % 20, diastolic = 80, pulse = 65,
                note = if (i % 3 == 0) "A longer note that should wrap onto a second line in the PDF table cell" else null,
                createdAt = 0, updatedAt = 0,
            ),
            listOf(GlucoseReading(context = GlucoseContext.FASTING, valueMgDl = 90 + i % 15)),
        )
    }

    private fun render(n: Int): Pair<File, Int> {
        val model = ReportBuilder.build(entries(n), DateRange(null, today), today)
        val file = File(context.cacheDir, "test-report.pdf")
        file.outputStream().use { PdfReportWriter(context).write(model, "Test Name", today, it) }
        val pages = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { it.pageCount }
        }
        return file to pages
    }

    @Test
    fun emptyReportHasOnePage() {
        val (file, pages) = render(0)
        assertTrue(file.readBytes().copyOf(4).contentEquals("%PDF".toByteArray()))
        assertEquals(1, pages)
        file.delete()
    }

    @Test
    fun longReportPaginates() {
        val (file, pages) = render(150)
        assertTrue(pages >= 4)
        file.delete()
    }
}
