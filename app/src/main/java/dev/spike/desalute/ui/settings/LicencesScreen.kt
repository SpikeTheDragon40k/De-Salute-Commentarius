package dev.spike.desalute.ui.settings

import androidx.annotation.RawRes
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import dev.spike.desalute.R

private class Licence(@StringRes val title: Int, @StringRes val covers: Int, @RawRes val text: Int)

private val licences = listOf(
    Licence(R.string.licence_gpl_title, R.string.licence_gpl_covers, R.raw.licence_gpl3),
    Licence(R.string.licence_apache_title, R.string.licence_apache_covers, R.raw.licence_apache2),
    Licence(R.string.licence_sqlcipher_title, R.string.licence_sqlcipher_covers, R.raw.licence_sqlcipher),
    Licence(R.string.licence_ofl_title, R.string.licence_ofl_covers, R.raw.licence_ofl),
)

/** The full text of every licence shipped in the APK; tap a heading to show it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LicencesScreen(onBack: () -> Unit) {
    val resources = LocalResources.current
    var open by remember { mutableStateOf<Int?>(null) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.licences_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.nav_back))
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            items(licences, key = { it.text }) { licence ->
                val expanded = open == licence.text
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button) { open = if (expanded) null else licence.text }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Text(stringResource(licence.title), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(licence.covers),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (expanded) {
                    val text = remember(licence.text) {
                        resources.openRawResource(licence.text).bufferedReader().use { it.readText() }
                    }
                    SelectionContainer {
                        Text(
                            text,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
                HorizontalDivider()
            }
        }
    }
}
