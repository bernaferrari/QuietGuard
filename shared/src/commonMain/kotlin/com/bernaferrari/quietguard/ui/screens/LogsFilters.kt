package com.bernaferrari.quietguard.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bernaferrari.quietguard.generated.resources.Res
import com.bernaferrari.quietguard.generated.resources.action_clear_search
import com.bernaferrari.quietguard.generated.resources.menu_protocol_other
import com.bernaferrari.quietguard.generated.resources.menu_protocol_tcp
import com.bernaferrari.quietguard.generated.resources.menu_protocol_udp
import com.bernaferrari.quietguard.generated.resources.menu_search
import com.bernaferrari.quietguard.generated.resources.menu_traffic_allowed
import com.bernaferrari.quietguard.generated.resources.menu_traffic_blocked
import com.bernaferrari.quietguard.generated.resources.ui_filter_all
import com.bernaferrari.quietguard.generated.resources.ui_filter_empty
import com.bernaferrari.quietguard.generated.resources.ui_logs_filter_protocol
import com.bernaferrari.quietguard.ui.components.AppIcon
import com.bernaferrari.quietguard.ui.components.ConnectedToggleButtonRow
import com.bernaferrari.quietguard.ui.icons.Icon
import com.bernaferrari.quietguard.ui.icons.MaterialIcon
import com.bernaferrari.quietguard.ui.icons.MaterialSymbols
import com.bernaferrari.quietguard.ui.theme.spacing
import org.jetbrains.compose.resources.stringResource

internal data class AppPickerOption(
    val uid: Int,
    val label: String,
    val count: Int,
    val packageName: String?,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AppPickerField(
    options: List<AppPickerOption>,
    selectedUid: Int?,
    onSelectUid: (Int?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = MaterialTheme.spacing
    var expanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val allAppsLabel = stringResource(Res.string.ui_filter_all)

    val selectedOption = options.firstOrNull { it.uid == selectedUid }
    val selectedLabel = selectedOption?.label ?: allAppsLabel
    val totalCount = remember(options) { options.sumOf { it.count } }
    val filteredOptions = remember(options, searchQuery) {
        val query = searchQuery.trim()
        if (query.isBlank()) options
        else options.filter { option ->
            option.label.contains(query, ignoreCase = true) ||
                option.packageName?.contains(query, ignoreCase = true) == true ||
                option.uid.toString().contains(query)
        }
    }

    Box(modifier = modifier) {
        Surface(
            onClick = { expanded = !expanded },
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(24.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = spacing.medium, vertical = spacing.small),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.small),
            ) {
                Icon(
                    icon = MaterialSymbols.Filled.Apps,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = selectedLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = (selectedOption?.count ?: totalCount).toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Icon(
                    icon = MaterialSymbols.Filled.ArrowDropDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (expanded) {
            val dismiss = {
                expanded = false
                searchQuery = ""
            }
            ModalBottomSheet(onDismissRequest = dismiss) {
                Column(
                    modifier = Modifier.padding(horizontal = spacing.default),
                    verticalArrangement = Arrangement.spacedBy(spacing.small),
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = MaterialTheme.shapes.extraLarge,
                        placeholder = { Text(text = stringResource(Res.string.menu_search)) },
                        leadingIcon = {
                            Icon(
                                icon = MaterialSymbols.Filled.Search,
                                contentDescription = null,
                            )
                        },
                        trailingIcon = if (searchQuery.isNotBlank()) {
                            {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(
                                        icon = MaterialSymbols.Filled.Close,
                                        contentDescription = stringResource(Res.string.action_clear_search),
                                    )
                                }
                            }
                        } else {
                            null
                        },
                    )

                    LazyColumn(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(bottom = spacing.large),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (searchQuery.isBlank()) {
                            item(key = "all_apps_option") {
                                AppPickerRow(
                                    label = allAppsLabel,
                                    count = totalCount,
                                    packageName = null,
                                    selected = selectedUid == null,
                                    onClick = {
                                        onSelectUid(null)
                                        dismiss()
                                    },
                                )
                            }
                        }
                        if (filteredOptions.isEmpty() && searchQuery.isNotBlank()) {
                            item {
                                Text(
                                    text = stringResource(Res.string.ui_filter_empty),
                                    modifier = Modifier.padding(spacing.default),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        items(
                            items = filteredOptions,
                            key = { it.uid },
                        ) { option ->
                            AppPickerRow(
                                label = option.label,
                                count = option.count,
                                packageName = option.packageName,
                                selected = selectedUid == option.uid,
                                onClick = {
                                    onSelectUid(option.uid)
                                    dismiss()
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppPickerRow(
    label: String,
    count: Int,
    packageName: String?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val rowColor = if (selected) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val textColor = if (selected) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = rowColor,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 56.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            AppIcon(packageName = packageName, size = 32.dp, cornerRadius = 10.dp)
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun LogsOutcomeRow(
    selected: LogsOutcomeFilter,
    onSelect: (LogsOutcomeFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    data class Option(val filter: LogsOutcomeFilter, val label: String, val filled: MaterialIcon, val outlined: MaterialIcon)
    val options = listOf(
        Option(LogsOutcomeFilter.All, stringResource(Res.string.ui_filter_all), MaterialSymbols.Filled.Public, MaterialSymbols.Outlined.Public),
        Option(LogsOutcomeFilter.Blocked, stringResource(Res.string.menu_traffic_blocked), MaterialSymbols.Filled.Block, MaterialSymbols.Outlined.Block),
        Option(LogsOutcomeFilter.Allowed, stringResource(Res.string.menu_traffic_allowed), MaterialSymbols.Filled.CheckCircle, MaterialSymbols.Outlined.CheckCircle),
    )
    ConnectedToggleButtonRow(
        options = options,
        selected = options.first { it.filter == selected },
        onSelect = { onSelect(it.filter) },
        label = { it.label },
        icon = { option, checked -> if (checked) option.filled else option.outlined },
        modifier = modifier,
    )
}

/** Protocol is a rarer filter, so it lives behind one app bar button that shows when it's narrowed. */
@Composable
internal fun ProtocolFilterButton(
    selected: LogsProtocolFilter,
    onSelect: (LogsProtocolFilter) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val options = listOf(
        LogsProtocolFilter.All to stringResource(Res.string.ui_filter_all),
        LogsProtocolFilter.Tcp to stringResource(Res.string.menu_protocol_tcp),
        LogsProtocolFilter.Udp to stringResource(Res.string.menu_protocol_udp),
        LogsProtocolFilter.Other to stringResource(Res.string.menu_protocol_other),
    )
    Box {
        BadgedBox(
            badge = {
                if (selected != LogsProtocolFilter.All) Badge(Modifier.offset(x = (-6).dp, y = 6.dp))
            },
        ) {
            IconButton(onClick = { expanded = true }) {
                Icon(
                    icon = MaterialSymbols.Filled.FilterList,
                    contentDescription = stringResource(Res.string.ui_logs_filter_protocol),
                )
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            Text(
                text = stringResource(Res.string.ui_logs_filter_protocol),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            options.forEach { (filter, label) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    trailingIcon = {
                        if (filter == selected) Icon(icon = MaterialSymbols.Filled.Check, contentDescription = null)
                    },
                    onClick = {
                        onSelect(filter)
                        expanded = false
                    },
                )
            }
        }
    }
}
