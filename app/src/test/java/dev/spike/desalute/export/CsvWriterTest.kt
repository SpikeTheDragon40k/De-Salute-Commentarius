package dev.spike.desalute.export

import dev.spike.desalute.data.GlucoseContext
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvWriterTest {
    private val at = ZonedDateTime.of(2026, 11, 23, 8, 5, 0, 0, ZoneId.of("Europe/Rome"))

    private fun row(note: String?, glucose: Int? = 95) =
        ReportRow.EntryRow(at, glucose, glucose?.let { GlucoseContext.FASTING }, 130, 85, 70, note, complete = glucose != null)

    private fun lines(csv: String) = csv.removePrefix("﻿").split("\r\n")

    @Test
    fun headerAndRow() {
        val l = lines(CsvWriter.write(listOf(row("ok")), ','))
        assertEquals("date,glucose_mg_dl,glucose_context,systolic_mmhg,diastolic_mmhg,pulse_bpm,weight_kg,note", l[0])
        assertEquals("2026-11-23T08:05:00+01:00,95,fasting,130,85,70,,ok", l[1])
        assertEquals("", l.last())
    }

    @Test
    fun startsWithBom() {
        assertTrue(CsvWriter.write(emptyList(), ',').startsWith("﻿"))
    }

    @Test
    fun semicolonForItalian() {
        assertEquals(';', CsvWriter.delimiterFor("it-IT"))
        assertEquals(',', CsvWriter.delimiterFor("en"))
        val l = lines(CsvWriter.write(listOf(row("a,b")), ';'))
        assertEquals("date;glucose_mg_dl;glucose_context;systolic_mmhg;diastolic_mmhg;pulse_bpm;weight_kg;note", l[0])
        assertTrue(l[1].endsWith(";a,b"))
    }

    @Test
    fun quotesAndEscapes() {
        assertEquals("\"say \"\"hi\"\"\"", CsvWriter.field("say \"hi\"", ','))
        assertEquals("\"a,b\"", CsvWriter.field("a,b", ','))
        assertEquals("\"line1\nline2\"", CsvWriter.field("line1\nline2", ','))
        assertEquals("\" padded \"", CsvWriter.field(" padded ", ','))
        assertEquals("plain", CsvWriter.field("plain", ','))
    }

    @Test
    fun formulaInjectionIsNeutralised() {
        for (bad in listOf("=1+1", "+cmd", "-2", "@SUM(A1)", "\tx", "\rx")) {
            assertTrue(bad, CsvWriter.text(bad).startsWith("'"))
        }
        assertEquals("normal note", CsvWriter.text("normal note"))
        val l = lines(CsvWriter.write(listOf(row("=HYPERLINK(\"x\")")), ','))
        assertTrue(l[1], l[1].endsWith(",\"'=HYPERLINK(\"\"x\"\")\""))
    }

    @Test
    fun missingGlucoseAndNoteAreEmpty() {
        val l = lines(CsvWriter.write(listOf(row(null, glucose = null)), ','))
        assertEquals("2026-11-23T08:05:00+01:00,,,130,85,70,,", l[1])
    }

    @Test
    fun unicodeNotesAreKept() {
        val l = lines(CsvWriter.write(listOf(row("dopo caffè ☕")), ','))
        assertTrue(l[1].endsWith(",dopo caffè ☕"))
    }

    @Test
    fun glucoseOnlyRowLeavesPressureEmpty() {
        val r = ReportRow.EntryRow(at, 142, GlucoseContext.POST_MEAL, null, null, null, null, complete = false)
        assertEquals("2026-11-23T08:05:00+01:00,142,post_meal,,,,,", lines(CsvWriter.write(listOf(r), ','))[1])
    }

    @Test
    fun weightUsesPointWithCommaAndCommaWithSemicolon() {
        val r = ReportRow.EntryRow(at, null, null, null, null, null, null, weightGrams = 72_400, complete = false)
        assertEquals("2026-11-23T08:05:00+01:00,,,,,,72.4,", lines(CsvWriter.write(listOf(r), ','))[1])
        assertEquals("2026-11-23T08:05:00+01:00;;;;;;72,4;", lines(CsvWriter.write(listOf(r), ';'))[1])
    }
}
