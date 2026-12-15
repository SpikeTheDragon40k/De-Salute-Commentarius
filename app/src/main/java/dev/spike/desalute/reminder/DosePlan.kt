package dev.spike.desalute.reminder

import dev.spike.desalute.data.DoseSlots
import dev.spike.desalute.data.DoseSlots.isOn
import dev.spike.desalute.data.DoseSlots.localTime
import dev.spike.desalute.data.MedicationTime
import dev.spike.desalute.data.MedicationWithTimes
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** One scheduled time of one medication. [name] is kept only when names may be shown. */
data class PlannedDose(
    val medicationId: Long,
    val name: String?,
    val minuteOfDay: Int,
    val daysMask: Int,
    /** The medication's creation time: no dose is due before that day. */
    val startsAt: Long,
)

/**
 * A medication expected to reach its "running low" threshold at [from] (epoch milliseconds),
 * assuming the scheduled doses are taken. [notified] once its notification was shown.
 */
data class LowStock(
    val medicationId: Long,
    val name: String?,
    val from: Long,
    val notified: Boolean = false,
)

/**
 * What the dose alarms need while the diary is locked: the schedule copied out of the encrypted
 * database (written each time it is unlocked) and the time up to which reminders were handled.
 */
data class DosePlan(
    val doses: List<PlannedDose> = emptyList(),
    /** Epoch milliseconds; slots up to here were notified or seen in the app. Null = never. */
    val handledUpTo: Long? = null,
    val lowStock: List<LowStock> = emptyList(),
) {
    /** Running-low warnings due by [now] and not shown yet. */
    fun lowDue(now: Long): List<LowStock> = lowStock.filter { !it.notified && it.from <= now }

    /** Keeps "already shown" from [previous] for medications that are still low at [now]. */
    fun keepNotified(previous: DosePlan, now: Long): DosePlan = copy(
        lowStock = lowStock.map { l ->
            val shown = previous.lowStock.any { it.medicationId == l.medicationId && it.notified }
            l.copy(notified = shown && l.from <= now)
        },
    )

    private fun PlannedDose.time() = MedicationTime(medicationId = medicationId, minuteOfDay = minuteOfDay, daysMask = daysMask, units = 1)

    private fun PlannedDose.firstDay(zone: ZoneId): LocalDate = Instant.ofEpochMilli(startsAt).atZone(zone).toLocalDate()

    /** Every slot of [day], as (time, dose), in [zone]. */
    private fun slotsOn(day: LocalDate, zone: ZoneId): List<Pair<ZonedDateTime, PlannedDose>> =
        doses.filter { !day.isBefore(it.firstDay(zone)) && it.time().isOn(day.dayOfWeek) }
            .map { day.atTime(it.time().localTime()).atZone(zone) to it }

    /** The first time strictly after [now] at which a dose is due, or null with nothing scheduled. */
    fun nextFire(now: ZonedDateTime): ZonedDateTime? {
        // Eight days cover every weekly pattern, including "only today's day, already past".
        for (offset in 0L..8L) {
            val day = now.toLocalDate().plusDays(offset)
            slotsOn(day, now.zone).map { it.first }.filter { it.isAfter(now) }.minOrNull()?.let { return it }
        }
        return null
    }

    /** The doses due at exactly [at] (several medications can share a time). */
    fun dueAt(at: ZonedDateTime): List<PlannedDose> =
        slotsOn(at.toLocalDate(), at.zone).filter { it.first.toInstant() == at.toInstant() }.map { it.second }

    /**
     * How many slots fell after [handledUpTo] and up to [until] (inclusive), at most a week back:
     * reminders that could not be shown, e.g. while the phone was off.
     */
    fun missed(until: ZonedDateTime): Int {
        val from = handledUpTo ?: return 0
        val weekAgo = until.minusDays(MISSED_LOOK_BACK_DAYS).toInstant().toEpochMilli()
        val start = maxOf(from, weekAgo)
        if (start >= until.toInstant().toEpochMilli()) return 0
        var count = 0
        var day = Instant.ofEpochMilli(start).atZone(until.zone).toLocalDate()
        while (!day.isAfter(until.toLocalDate())) {
            count += slotsOn(day, until.zone).count { (t, _) ->
                val ms = t.toInstant().toEpochMilli()
                ms > start && ms <= until.toInstant().toEpochMilli()
            }
            day = day.plusDays(1)
        }
        return count
    }

    companion object {
        const val VERSION = 2
        const val MISSED_LOOK_BACK_DAYS = 7L

        /**
         * The day [m] reaches its threshold if every scheduled dose is taken: the first whole day
         * d with floor((stock - d × perDay) / perDay) <= reorderDays. Null without a warning or a
         * schedule.
         */
        fun lowFrom(m: MedicationWithTimes, today: LocalDate): LocalDate? {
            val perDay = DoseSlots.unitsPerDay(m.times)
            val threshold = m.medication.reorderDays
            if (perDay <= 0.0 || threshold <= 0) return null
            val x = m.medication.stock / perDay - threshold - 1
            val days = maxOf(0L, kotlin.math.floor(x).toLong() + 1)
            return today.plusDays(days)
        }

        /** The plan for [meds]; names are left out unless [withNames]. */
        fun from(
            meds: List<MedicationWithTimes>,
            withNames: Boolean,
            handledUpTo: Long?,
            today: LocalDate = LocalDate.now(),
            zone: ZoneId = ZoneId.systemDefault(),
        ) = DosePlan(
            doses = meds.flatMap { m ->
                m.times.map { t ->
                    PlannedDose(
                        medicationId = m.medication.id,
                        name = m.medication.name.takeIf { withNames },
                        minuteOfDay = t.minuteOfDay,
                        daysMask = t.daysMask,
                        startsAt = m.medication.createdAt,
                    )
                }
            },
            handledUpTo = handledUpTo,
            lowStock = meds.mapNotNull { m ->
                lowFrom(m, today)?.let { day ->
                    LowStock(
                        medicationId = m.medication.id,
                        name = m.medication.name.takeIf { withNames },
                        from = day.atStartOfDay(zone).toInstant().toEpochMilli(),
                    )
                }
            },
        )

        fun encode(plan: DosePlan): ByteArray {
            val bytes = ByteArrayOutputStream()
            DataOutputStream(bytes).use { out ->
                out.writeInt(VERSION)
                out.writeLong(plan.handledUpTo ?: -1L)
                out.writeInt(plan.doses.size)
                for (d in plan.doses) {
                    out.writeLong(d.medicationId)
                    out.writeBoolean(d.name != null)
                    if (d.name != null) out.writeUTF(d.name)
                    out.writeInt(d.minuteOfDay)
                    out.writeInt(d.daysMask)
                    out.writeLong(d.startsAt)
                }
                // version 2: running-low warnings
                out.writeInt(plan.lowStock.size)
                for (l in plan.lowStock) {
                    out.writeLong(l.medicationId)
                    out.writeBoolean(l.name != null)
                    if (l.name != null) out.writeUTF(l.name)
                    out.writeLong(l.from)
                    out.writeBoolean(l.notified)
                }
            }
            return bytes.toByteArray()
        }

        /** @throws IOException if the bytes are not a plan this version can read. */
        fun decode(bytes: ByteArray): DosePlan {
            DataInputStream(ByteArrayInputStream(bytes)).use { input ->
                val version = input.readInt()
                if (version !in 1..VERSION) throw IOException("Unknown dose plan version $version")
                val handled = input.readLong().takeIf { it >= 0 }
                val count = input.readInt()
                if (count !in 0..MAX_DOSES) throw IOException("Bad dose count $count")
                val doses = List(count) {
                    val id = input.readLong()
                    val name = if (input.readBoolean()) input.readUTF() else null
                    val minute = input.readInt()
                    val mask = input.readInt()
                    val starts = input.readLong()
                    if (minute !in 0 until 24 * 60) throw IOException("Bad minute $minute")
                    PlannedDose(id, name, minute, mask, starts)
                }
                val low = if (version >= 2) {
                    val n = input.readInt()
                    if (n !in 0..MAX_DOSES) throw IOException("Bad low-stock count $n")
                    List(n) {
                        val id = input.readLong()
                        val name = if (input.readBoolean()) input.readUTF() else null
                        LowStock(id, name, input.readLong(), input.readBoolean())
                    }
                } else {
                    emptyList()
                }
                return DosePlan(doses, handled, low)
            }
        }

        private const val MAX_DOSES = 100_000
    }
}
