package com.smyddevstudio.kanako.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.smyddevstudio.kanako.R
import com.smyddevstudio.kanako.ui.navigation.HelpTopic
import com.smyddevstudio.kanako.ui.theme.KanakoTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HowItWorksScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onNavigateToHome: () -> Unit = {},
    initialTopic: HelpTopic = HelpTopic.FLOATING_READER,
    onResetFirstUseTips: () -> Unit = {},
    firstUseTipsReset: Boolean = false
) {
    var topic by rememberSaveable { mutableStateOf(initialTopic) }
    var tipsReset by rememberSaveable { mutableStateOf(false) }
    val isTipsReset = firstUseTipsReset || tipsReset
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.how_title), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.navigate_back))
                    }
                }
            )
        }
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxWidth()
                .verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                Text(stringResource(R.string.how_intro), style = MaterialTheme.typography.bodyLarge)
                FlowRow(
                    modifier = Modifier.selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    HelpTopic.entries.forEach { option ->
                        val label = stringResource(when (option) {
                            HelpTopic.FLOATING_READER -> R.string.help_floating
                            HelpTopic.CAMERA -> R.string.camera_title
                            HelpTopic.APPEARANCE -> R.string.preferences_reading_appearance
                            HelpTopic.PRIVACY -> R.string.preferences_privacy
                            HelpTopic.TROUBLESHOOTING -> R.string.help_troubleshooting
                        })
                        FilterChip(
                            selected = topic == option,
                            onClick = { topic = option },
                            label = { Text(label) },
                            border = null,
                            trailingIcon = if (topic == option) {
                                { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                            } else null,
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                selectedContainerColor = MaterialTheme.colorScheme.secondary,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondary,
                                selectedTrailingIconColor = MaterialTheme.colorScheme.onSecondary
                            ),
                            modifier = Modifier.heightIn(min = 48.dp).clearAndSetSemantics {
                                role = Role.RadioButton
                                selected = topic == option
                                text = AnnotatedString(label)
                                onClick { topic = option; true }
                            }
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when (topic) {
                        HelpTopic.FLOATING_READER -> {
                            ReadingExplanation(stringResource(R.string.how_start_title), stringResource(R.string.how_start), stepNumber = 1)
                            ReadingExplanation(stringResource(R.string.how_tap_title), stringResource(R.string.how_tap), stepNumber = 2)
                            ReadingExplanation(stringResource(R.string.how_move_title), stringResource(R.string.how_move), stepNumber = 3)
                            ReadingExplanation(stringResource(R.string.how_stop_title), stringResource(R.string.how_stop), stepNumber = 4)
                            ReadingExplanation(stringResource(R.string.how_tile_title), stringResource(R.string.how_tile))
                        }
                        HelpTopic.CAMERA -> {
                            ReadingExplanation(stringResource(R.string.how_camera_live_title), stringResource(R.string.how_camera_live), stepNumber = 1)
                            ReadingExplanation(stringResource(R.string.how_camera_result_title), stringResource(R.string.how_camera_result), stepNumber = 2)
                        }
                        HelpTopic.APPEARANCE -> {
                            ReadingExplanation(stringResource(R.string.how_preferences_style_title), stringResource(R.string.how_preferences_style))
                            ReadingExplanation(stringResource(R.string.how_preferences_modes_title), stringResource(R.string.how_preferences_modes))
                            ReadingExplanation(stringResource(R.string.how_preferences_keyboard_title), stringResource(R.string.how_preferences_keyboard))
                        }
                        HelpTopic.PRIVACY -> {
                            ReadingExplanation(stringResource(R.string.how_privacy_title), stringResource(R.string.how_privacy))
                            ReadingExplanation(stringResource(R.string.how_capture_scope_title), stringResource(R.string.how_capture_scope))
                            ReadingExplanation(stringResource(R.string.how_offline_title), stringResource(R.string.how_offline))
                        }
                        HelpTopic.TROUBLESHOOTING -> {
                            ReadingExplanation(stringResource(R.string.how_limits_title), stringResource(R.string.how_limits))
                            ReadingExplanation(stringResource(R.string.how_recovery_title), stringResource(R.string.how_recovery))
                        }
                    }
                }
                OutlinedButton(
                    onClick = {
                        onResetFirstUseTips()
                        tipsReset = true
                    },
                    enabled = !isTipsReset,
                    modifier = Modifier.align(Alignment.CenterHorizontally).heightIn(min = 48.dp)
                ) {
                    if (isTipsReset) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                    }
                    Text(stringResource(R.string.reset_tips_button))
                }
                if (isTipsReset) {
                    Text(
                        text = stringResource(R.string.reset_tips_done),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                }
                OutlinedButton(onClick = onNavigateToHome,
                    modifier = Modifier.align(Alignment.CenterHorizontally).heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.home_return))
                }
            }
        }
    }
}

@Composable
private fun ReadingExplanation(
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    stepNumber: Int? = null
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            if (stepNumber != null) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stepNumber.toString(),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun HowItWorksScreenPreview() {
    KanakoTheme { HowItWorksScreen(onBack = {}) }
}
