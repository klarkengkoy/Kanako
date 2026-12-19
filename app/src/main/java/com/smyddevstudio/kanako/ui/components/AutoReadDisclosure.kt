package com.smyddevstudio.kanako.ui.components

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.smyddevstudio.kanako.R
import com.smyddevstudio.kanako.ui.theme.KanakoUiProfile

@Composable
internal fun SnapshotDisclosureDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scopeRes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        R.string.snapshot_disclosure_scope_app
    } else {
        R.string.snapshot_disclosure_scope_screen
    }
    ScannableDisclosureDialog(
        title = stringResource(R.string.snapshot_disclosure_title),
        summary = stringResource(R.string.snapshot_disclosure_summary),
        points = listOf(
            DisclosurePoint(
                icon = Icons.Rounded.Smartphone,
                title = stringResource(R.string.snapshot_disclosure_point_device_title),
                body = stringResource(R.string.snapshot_disclosure_point_device_body)
            ),
            DisclosurePoint(
                icon = Icons.Rounded.Lock,
                title = stringResource(R.string.snapshot_disclosure_point_sensitive_title),
                body = stringResource(R.string.snapshot_disclosure_point_sensitive_body)
            ),
            DisclosurePoint(
                icon = Icons.Rounded.TouchApp,
                title = stringResource(R.string.snapshot_disclosure_point_manual_title),
                body = stringResource(R.string.snapshot_disclosure_point_manual_body)
            )
        ),
        footnote = stringResource(scopeRes),
        nextStepTitle = stringResource(R.string.snapshot_disclosure_next_title),
        nextStepBody = stringResource(R.string.setup_accessibility_hint),
        confirmLabel = stringResource(R.string.snapshot_disclosure_continue),
        dismissLabel = stringResource(R.string.snapshot_disclosure_cancel),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        modifier = modifier
    )
}

@Composable
internal fun AutoReadDisclosure(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    ScannableDisclosureDialog(
        title = stringResource(R.string.auto_read_title),
        summary = stringResource(R.string.auto_read_summary),
        points = listOf(
            DisclosurePoint(
                icon = Icons.Rounded.HourglassTop,
                title = stringResource(R.string.auto_read_point_trigger_title),
                body = stringResource(R.string.auto_read_point_trigger_body)
            ),
            DisclosurePoint(
                icon = Icons.Rounded.Smartphone,
                title = stringResource(R.string.auto_read_point_device_title),
                body = stringResource(R.string.auto_read_point_device_body)
            ),
            DisclosurePoint(
                icon = Icons.Rounded.Lock,
                title = stringResource(R.string.auto_read_point_control_title),
                body = stringResource(R.string.auto_read_point_control_body)
            )
        ),
        footnote = null,
        confirmLabel = stringResource(R.string.auto_read_enable),
        dismissLabel = stringResource(R.string.snapshot_disclosure_cancel),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        modifier = modifier
    )
}

private data class DisclosurePoint(
    val icon: ImageVector,
    val title: String,
    val body: String
)

@Composable
private fun ScannableDisclosureDialog(
    title: String,
    summary: String,
    points: List<DisclosurePoint>,
    footnote: String?,
    confirmLabel: String,
    dismissLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    nextStepTitle: String? = null,
    nextStepBody: String? = null
) {
    KanakoDialog(
        onDismissRequest = onDismiss,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(KanakoUiProfile.dialogContentPadding),
            verticalArrangement = Arrangement.spacedBy(KanakoUiProfile.dialogParagraphGap)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                points.forEach { point ->
                    Row(
                        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = point.icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = point.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = point.body,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            if (footnote != null) {
                Text(
                    text = footnote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (nextStepTitle != null && nextStepBody != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp).semantics(mergeDescendants = true) {},
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = nextStepTitle,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = nextStepBody,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                KanakoButton(
                    onClick = onConfirm,
                    modifier = Modifier.fillMaxWidth().heightIn(min = KanakoUiProfile.dialogActionHeight)
                ) {
                    Text(confirmLabel, fontWeight = FontWeight.Bold)
                }
                KanakoTextButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text(dismissLabel, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
