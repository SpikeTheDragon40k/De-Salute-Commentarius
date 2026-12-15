package dev.spike.desalute.reminder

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
 * What the dose alarms need while the diary is locked: the schedule copied out of the encrypted
 * database (written each time it is unlocked) and the time up to which reminders were handled.
 */
data class DosePlan(
    val doses: List<PlannedDose> = emptyList(),
    /** Epoch milliseconds; slots up to here were notified or seen in the app. Null = never. */
    val handledUpTo: Long? = null,
) {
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
        const val VERSION = 1
        const val MISSED_LOOK_BACK_DAYS = 7L

        /** The plan for [meds]; names are left out unless [withNames]. */
        fun from(meds: List<MedicationWithTimes>, withNames: Boolean, handledUpTo: Long?) = DosePlan(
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
            }
            return bytes.toByteArray()
        }

        /** @throws IOException if the bytes are not a plan this version can read. */
        fun decode(bytes: ByteArray): DosePlan {
            DataInputStream(ByteArrayInputStream(bytes)).use { input ->
                val version = input.readInt()
                if (version != VERSION) throw IOException("Unknown dose plan version $version")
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
                return DosePlan(doses, handled)
            }
        }

        private const val MAX_DOSES = 100_000
    }
}
