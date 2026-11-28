package dev.spike.desalute.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import dev.spike.desalute.R
import androidx.annotation.StringRes
import dev.spike.desalute.data.FieldError
import dev.spike.desalute.data.GlucoseContext
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

@Composable
@ReadOnlyComposable
fun currentLocale(): Locale = LocalConfiguration.current.locales[0] ?: Locale.ROOT

@Composable
@ReadOnlyComposable
fun dateFormatter(style: FormatStyle = FormatStyle.MEDIUM): DateTimeFormatter =
    DateTimeFormatter.ofLocalizedDate(style).withLocale(currentLocale())

@Composable
@ReadOnlyComposable
fun timeFormatter(): DateTimeFormatter =
    DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(currentLocale())

@Composable
@ReadOnlyComposable
fun FieldError.message(): String = when (this) {
    FieldError.Required -> stringResource(R.string.error_required)
    FieldError.NotANumber -> stringResource(R.string.error_not_a_number)
    is FieldError.OutOfRange -> stringResource(R.string.error_out_of_range, min, max)
    FieldError.DiastolicNotBelowSystolic -> stringResource(R.string.error_diastolic_not_below_systolic)
    is FieldError.TooLong -> stringResource(R.string.error_too_long, max)
    FieldError.InFuture -> stringResource(R.string.error_in_future)
    FieldError.NothingMeasured -> stringResource(R.string.error_nothing_measured)
}

@StringRes
fun GlucoseContext.labelRes(): Int = when (this) {
    GlucoseContext.FASTING -> R.string.glucose_fasting
    GlucoseContext.PRE_MEAL -> R.string.glucose_pre_meal
    GlucoseContext.POST_MEAL -> R.string.glucose_post_meal
    GlucoseContext.BEDTIME -> R.string.glucose_bedtime
    GlucoseContext.OTHER -> R.string.glucose_other
}
