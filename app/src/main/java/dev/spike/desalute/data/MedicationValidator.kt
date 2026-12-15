package dev.spike.desalute.data

/** Plausibility limits for what the user types about a medication; not medical limits. */
object MedicationValidator {
    const val NAME_MAX = 60
    val UNITS_PER_BOX = 1..999
    val STOCK = 0..9999
    val UNITS_PER_DOSE = 1..20
    val REORDER_DAYS = 0..60
    const val MAX_TIMES = 12

    enum class Field { NAME, UNITS_PER_BOX, STOCK, REORDER_DAYS, TIMES }

    data class Input(
        val name: String,
        val unitsPerBox: String,
        val stock: String,
        val reorderDays: String,
        val times: List<MedicationTime>,
    )

    data class Valid(val name: String, val unitsPerBox: Int, val stock: Int, val reorderDays: Int, val times: List<MedicationTime>)

    /** Either the parsed values or the fields that are wrong. */
    fun validate(i: Input): Pair<Valid?, Set<Field>> {
        val errors = mutableSetOf<Field>()
        val name = i.name.trim()
        if (name.isEmpty() || name.length > NAME_MAX) errors += Field.NAME
        val perBox = i.unitsPerBox.trim().toIntOrNull()?.takeIf { it in UNITS_PER_BOX } ?: run { errors += Field.UNITS_PER_BOX; 0 }
        val stock = i.stock.trim().toIntOrNull()?.takeIf { it in STOCK } ?: run { errors += Field.STOCK; 0 }
        val reorder = i.reorderDays.trim().toIntOrNull()?.takeIf { it in REORDER_DAYS } ?: run { errors += Field.REORDER_DAYS; 0 }
        val timesOk = i.times.size <= MAX_TIMES && i.times.all {
            it.minuteOfDay in 0 until 24 * 60 && it.daysMask and DoseSlots.EVERY_DAY != 0 && it.units in UNITS_PER_DOSE
        } && i.times.map { it.minuteOfDay to it.daysMask }.let { it.size == it.toSet().size }
        if (!timesOk) errors += Field.TIMES
        return if (errors.isEmpty()) Valid(name, perBox, stock, reorder, i.times) to emptySet() else null to errors
    }
}
