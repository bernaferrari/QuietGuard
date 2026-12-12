package com.bernaferrari.quietguard.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bernaferrari.quietguard.generated.resources.Res
import com.bernaferrari.quietguard.generated.resources.log_reason
import com.bernaferrari.quietguard.generated.resources.log_reason_proxy
import com.bernaferrari.quietguard.generated.resources.log_reason_hostname
import com.bernaferrari.quietguard.generated.resources.log_reason_handshake
import com.bernaferrari.quietguard.generated.resources.log_reason_dns
import com.bernaferrari.quietguard.generated.resources.action_copy
import com.bernaferrari.quietguard.generated.resources.menu_traffic_allowed
import com.bernaferrari.quietguard.generated.resources.menu_traffic_blocked
import com.bernaferrari.quietguard.generated.resources.status_copied
import com.bernaferrari.quietguard.generated.resources.ui_log_details_address
import com.bernaferrari.quietguard.generated.resources.ui_log_details_app_id
import com.bernaferrari.quietguard.generated.resources.ui_log_details_destination
import com.bernaferrari.quietguard.generated.resources.ui_log_details_protocol
import com.bernaferrari.quietguard.generated.resources.ui_log_details_time
import com.bernaferrari.quietguard.generated.resources.ui_log_open_app_rules
import com.bernaferrari.quietguard.generated.resources.ui_multicast_all_nodes
import com.bernaferrari.quietguard.generated.resources.ui_multicast_all_routers
import com.bernaferrari.quietguard.generated.resources.ui_multicast_ipv4
import com.bernaferrari.quietguard.generated.resources.ui_multicast_ipv6
import com.bernaferrari.quietguard.generated.resources.ui_multicast_local_ipv6
import com.bernaferrari.quietguard.platform.BlockReason
import com.bernaferrari.quietguard.platform.LogEntry
import com.bernaferrari.quietguard.ui.components.AppIcon
import com.bernaferrari.quietguard.ui.components.GroupPosition
import com.bernaferrari.quietguard.ui.components.groupItemShape
import com.bernaferrari.quietguard.ui.icons.Icon
import com.bernaferrari.quietguard.ui.icons.MaterialIcon
import com.bernaferrari.quietguard.ui.icons.MaterialSymbols
import com.bernaferrari.quietguard.ui.theme.LocalMotion
import com.bernaferrari.quietguard.ui.theme.fastEffectsSpec
import com.bernaferrari.quietguard.ui.theme.spacing
import com.bernaferrari.quietguard.ui.theme.spatialSpec
import com.bernaferrari.quietguard.ui.theme.statusColors
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/** Container and content colors for the Allowed/Blocked badge. */
@Composable
private fun logStatusColors(isAllowed: Boolean): Pair<Color, Color> =
    if (isAllowed) {
        MaterialTheme.statusColors.allowedContainer to MaterialTheme.statusColors.onAllowedContainer
    } else {
        MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
    }


@Composable
internal fun AppLogGroupHeader(
    appName: String,
    packageName: String?,
    count: Int,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AppIcon(packageName = packageName, size = 20.dp, cornerRadius = 7.dp)
        Text(
            text = appName,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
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

@Composable
internal fun LogEntryCard(
    entry: LogEntry,
    appName: String,
    packageName: String?,
    showAppName: Boolean,
    position: GroupPosition,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isAllowed = entry.allowed > 0
    val (statusContainerColor, statusContentColor) = logStatusColors(isAllowed)
    val multicast = multicastLabels()
    val destinationPresentation = remember(entry.daddr, entry.dport, entry.dname, multicast) {
        buildDestinationPresentation(
            address = entry.daddr,
            port = entry.dport,
            domain = entry.dname,
            multicast = multicast,
        )
    }
    val fallbackAppIcon = if (entry.uid > 0) MaterialSymbols.Filled.Apps else MaterialSymbols.Filled.Public
    val protocolText = entry.protocolLabel.uppercase()
    val statusLabel = if (isAllowed) stringResource(Res.string.menu_traffic_allowed)
    else stringResource(Res.string.menu_traffic_blocked)
    val metadataText = "${entry.timeText} • $protocolText"
    val shape = groupItemShape(position)

    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        val contentVerticalPadding = if (showAppName) 12.dp else 13.dp
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = contentVerticalPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppIcon(
                packageName = packageName,
                size = 40.dp,
                cornerRadius = 12.dp,
                fallbackIcon = fallbackAppIcon,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (showAppName) {
                    Text(
                        text = appName,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = destinationPresentation.headline,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                destinationPresentation.detail?.let { address ->
                    Text(
                        text = address,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    modifier = Modifier.padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    StatusTextBadge(
                        text = statusLabel,
                        containerColor = statusContainerColor,
                        contentColor = statusContentColor,
                        icon = if (isAllowed) MaterialSymbols.Filled.CheckCircle else MaterialSymbols.Filled.Block,
                    )
                    Text(
                        text = metadataText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            Icon(
                icon = MaterialSymbols.Filled.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.56f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LogEntryDetailsSheet(
    entry: LogEntry,
    appName: String,
    packageName: String?,
    onDismiss: () -> Unit,
    onOpenAppRules: (() -> Unit)?,
) {
    val spacing = MaterialTheme.spacing
    val clipboardManager = LocalClipboardManager.current
    var copiedField by remember(entry) { mutableStateOf<String?>(null) }
    val isAllowed = entry.allowed > 0
    val (statusContainerColor, statusContentColor) = logStatusColors(isAllowed)
    val statusLabel = if (isAllowed) {
        stringResource(Res.string.menu_traffic_allowed)
    } else {
        stringResource(Res.string.menu_traffic_blocked)
    }
    val destination = buildDestinationPresentation(entry.daddr, entry.dport, entry.dname, multicastLabels())
    val fallbackAppIcon = if (entry.uid > 0) {
        MaterialSymbols.Filled.Apps
    } else {
        MaterialSymbols.Filled.Public
    }

    LaunchedEffect(copiedField) {
        if (copiedField != null) {
            delay(1_500)
            copiedField = null
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.extraLarge)
                .padding(bottom = spacing.extraLarge),
            verticalArrangement = Arrangement.spacedBy(spacing.default),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.small),
            ) {
                AppIcon(
                    packageName = packageName,
                    size = 40.dp,
                    cornerRadius = 12.dp,
                    fallbackIcon = fallbackAppIcon,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = appName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    packageName?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                StatusTextBadge(
                    text = statusLabel,
                    containerColor = statusContainerColor,
                    contentColor = statusContentColor,
                    icon = if (isAllowed) MaterialSymbols.Filled.CheckCircle else MaterialSymbols.Filled.Block,
                )
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(16.dp),
            ) {
                Column {
                    LogDetailRow(
                        label = stringResource(Res.string.ui_log_details_destination),
                        value = destination.headline,
                        showDivider = true,
                        copied = copiedField == "destination",
                        onCopy = {
                            clipboardManager.setText(AnnotatedString(destination.headline))
                            copiedField = "destination"
                        },
                    )
                    destination.detail?.let { address ->
                        LogDetailRow(
                            label = stringResource(Res.string.ui_log_details_address),
                            value = address,
                            showDivider = true,
                            copied = copiedField == "address",
                            onCopy = {
                                clipboardManager.setText(AnnotatedString(address))
                                copiedField = "address"
                            },
                        )
                    }
                    entry.blockReason?.let { reason ->
                        val description = when (reason) {
                            BlockReason.ProxyProtocol -> Res.string.log_reason_proxy
                            BlockReason.Hostname -> Res.string.log_reason_hostname
                            BlockReason.OversizedHandshake -> Res.string.log_reason_handshake
                            BlockReason.Dns -> Res.string.log_reason_dns
                        }
                        LogDetailRow(
                            label = stringResource(Res.string.log_reason),
                            value = stringResource(description),
                            showDivider = true,
                        )
                    }
                    LogDetailRow(
                        label = stringResource(Res.string.ui_log_details_protocol),
                        value = entry.protocolLabel.uppercase(),
                        showDivider = true,
                    )
                    LogDetailRow(
                        label = stringResource(Res.string.ui_log_details_time),
                        value = entry.timeText,
                        showDivider = entry.uid > 0,
                    )
                    if (entry.uid > 0) {
                        LogDetailRow(
                            label = stringResource(Res.string.ui_log_details_app_id),
                            value = entry.uid.toString(),
                            showDivider = false,
                        )
                    }
                }
            }

            // The usual next step after inspecting a connection is changing that app's rule.
            onOpenAppRules?.let { openRules ->
                FilledTonalButton(
                    onClick = openRules,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(icon = MaterialSymbols.Outlined.AppBlocking, contentDescription = null)
                    Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                    Text(text = stringResource(Res.string.ui_log_open_app_rules))
                }
            }
        }
    }
}

@Composable
private fun LogDetailRow(
    label: String,
    value: String,
    showDivider: Boolean,
    copied: Boolean = false,
    onCopy: (() -> Unit)? = null,
) {
    val motion = LocalMotion.current
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .width(84.dp)
                    .padding(vertical = 8.dp),
            )
            if (onCopy == null) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 8.dp),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(MaterialTheme.shapes.small)
                        .clickable(onClick = onCopy)
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = value,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val copiedFadeSpec = fastEffectsSpec<Float>()
                    val copiedScaleSpec = spatialSpec<Float>()
                    AnimatedContent(
                        targetState = copied,
                        transitionSpec = {
                            val initialScale = if (motion.reducedMotion) 1f else 0.7f
                            (fadeIn(copiedFadeSpec) + scaleIn(copiedScaleSpec, initialScale))
                                .togetherWith(
                                    fadeOut(copiedFadeSpec) + scaleOut(copiedFadeSpec, initialScale),
                                )
                        },
                        label = "copyStatusIcon",
                    ) { isCopied ->
                        Icon(
                            icon = if (isCopied) MaterialSymbols.Filled.Check else MaterialSymbols.Outlined.ContentCopy,
                            contentDescription = stringResource(
                                if (isCopied) Res.string.status_copied else Res.string.action_copy,
                            ),
                            modifier = Modifier.size(18.dp),
                            tint = if (isCopied) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        if (showDivider) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
            )
        }
    }
}

@Composable
private fun StatusTextBadge(
    text: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
    icon: MaterialIcon,
) {
    Surface(
        color = containerColor,
        shape = MaterialTheme.shapes.extraSmall,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(
                icon = icon,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = contentColor,
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
            )
        }
    }
}

private fun formatDestinationAddress(address: String, port: Int): String {
    if (port <= 0) return address
    return if (':' in address) "[$address]:$port" else "$address:$port"
}

private data class DestinationPresentation(
    val headline: String,
    val detail: String?,
)

private data class MulticastLabels(
    val allNodes: String,
    val allRouters: String,
    val localIpv6: String,
    val ipv6: String,
    val ipv4: String,
)

@Composable
private fun multicastLabels() = MulticastLabels(
    allNodes = stringResource(Res.string.ui_multicast_all_nodes),
    allRouters = stringResource(Res.string.ui_multicast_all_routers),
    localIpv6 = stringResource(Res.string.ui_multicast_local_ipv6),
    ipv6 = stringResource(Res.string.ui_multicast_ipv6),
    ipv4 = stringResource(Res.string.ui_multicast_ipv4),
)

private fun buildDestinationPresentation(
    address: String,
    port: Int,
    domain: String?,
    multicast: MulticastLabels,
): DestinationPresentation {
    val formattedAddress = formatDestinationAddress(address, port)
    val domainText = domain?.trim().orEmpty()
    if (domainText.isNotEmpty() && !domainText.equals(address, ignoreCase = true)) {
        return DestinationPresentation(
            headline = domainText,
            detail = formattedAddress,
        )
    }

    val normalized = address.trim().lowercase()
    val multicastHeadline = when {
        normalized == "ff02::1" -> multicast.allNodes
        normalized == "ff02::2" -> multicast.allRouters
        normalized.startsWith("ff02::") -> multicast.localIpv6
        normalized.startsWith("ff") -> multicast.ipv6
        isIpv4MulticastAddress(normalized) -> multicast.ipv4
        else -> null
    }
    return if (multicastHeadline == null) {
        DestinationPresentation(
            headline = formattedAddress,
            detail = null,
        )
    } else {
        DestinationPresentation(
            headline = multicastHeadline,
            detail = formattedAddress,
        )
    }
}

private fun isIpv4MulticastAddress(address: String): Boolean {
    val firstOctet = address.substringBefore('.').toIntOrNull() ?: return false
    return firstOctet in 224..239
}
