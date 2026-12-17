/*
 * Copyright (C) 2026 FIOIU8
 *
 * SPDX-License-Identifier: MIT
 */

package com.fioiu8.devinfo.feature.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fioiu8.devinfo.core.model.InfoCategory
import com.fioiu8.devinfo.core.model.ItemWithVisibility
import com.fioiu8.devinfo.core.privacy.displayValue
import com.fioiu8.devinfo.ui.DevInfoCard
import com.fioiu8.devinfo.ui.DevInfoCardLevel
import com.fioiu8.devinfo.ui.SegmentedGroup
import com.fioiu8.devinfo.ui.SegmentedRow
import com.fioiu8.devinfo.ui.displayNameResId
import com.fioiu8.devinfo.ui.motion.DevInfoStaggeredEntrance
import androidx.compose.ui.res.stringResource

@Immutable
internal data class CategorySummaryData(
    val category: InfoCategory,
    val count: Int,
    val preview: ItemWithVisibility?
)

/** Device identity heading that follows the compact top app bar. */
@Composable
internal fun DeviceOverviewHeader(items: List<ItemWithVisibility>) {
    val model = items.firstOrNull { it.item.key == "device_model" }?.item?.value
        ?: stringResource(R.string.status_unavailable)
    val subtitle = listOfNotNull(
        items.firstOrNull { it.item.key == "system_android_version" }?.item?.value?.let {
            "${stringResource(R.string.system_android_version)} $it"
        },
        items.firstOrNull { it.item.key == "system_cpu_arch" }?.item?.value?.let {
            "${stringResource(R.string.system_cpu_arch)} $it"
        },
    ).joinToString(" · ").ifBlank { stringResource(R.string.status_unavailable) }

    Column(
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = model,
            style = MaterialTheme.typography.headlineMediumEmphasized,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Compact status summary inspired by the reference dashboard's health card. */
@Composable
internal fun DeviceIdentitySummaryCard(items: List<ItemWithVisibility>) {
    val supportingText = stringResource(R.string.overview_device_summary_supporting, items.size)
    DevInfoCard(
        level = DevInfoCardLevel.EMPHASIS,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 112.dp, max = 132.dp)
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Storage,
                contentDescription = null,
                modifier = Modifier.size(30.dp),
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(R.string.overview_device_summary),
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    text = supportingText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Category entry group that previews one collected value for each page. */
@Composable
internal fun CategorySummaryGroup(
    summaries: List<CategorySummaryData>,
    maskSensitive: Boolean,
    onOpenDetails: (InfoCategory) -> Unit,
) {
    if (summaries.isEmpty()) return

    SegmentedGroup {
        summaries.forEachIndexed { index, summary ->
            val preview = summary.preview
            DevInfoStaggeredEntrance(index = index) {
                SegmentedRow(
                    title = stringResource(summary.category.displayNameResId()),
                    supporting = preview?.let {
                        val value = if (maskSensitive) {
                            displayValue(it.item.value, it.item.key, revealed = false)
                        } else {
                            it.item.value
                        }
                        stringResource(it.item.keyResId) + " · " + value
                    },
                    leadingIcon = categoryIcon(summary.category),
                    trailingValue = stringResource(R.string.items_count, summary.count),
                    showChevron = true,
                    onClick = { onOpenDetails(summary.category) },
                )
            }
        }
    }
}
