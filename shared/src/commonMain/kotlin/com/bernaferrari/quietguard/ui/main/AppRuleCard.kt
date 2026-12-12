package com.bernaferrari.quietguard.ui.main

import androidx.compose.animation.animateColor
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.bernaferrari.quietguard.domain.FirewallRule
import com.bernaferrari.quietguard.domain.NetworkRuleState
import com.bernaferrari.quietguard.generated.resources.Res
import com.bernaferrari.quietguard.generated.resources.menu_traffic_allowed
import com.bernaferrari.quietguard.generated.resources.menu_traffic_blocked
import com.bernaferrari.quietguard.generated.resources.rules_paused
import com.bernaferrari.quietguard.generated.resources.title_mobile
import com.bernaferrari.quietguard.generated.resources.title_wifi
import com.bernaferrari.quietguard.ui.components.AppIcon
import com.bernaferrari.quietguard.ui.components.DiagonalWipeIcon
import com.bernaferrari.quietguard.ui.components.GroupPosition
import com.bernaferrari.quietguard.ui.icons.MaterialIcon
import com.bernaferrari.quietguard.ui.icons.MaterialSymbols
import com.bernaferrari.quietguard.ui.theme.LocalMotion
import com.bernaferrari.quietguard.ui.theme.effectsSpec
import com.bernaferrari.quietguard.ui.theme.spatialSpec
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun AppSectionHeader(letter: String, showNetworks: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 32.dp, end = 32.dp, top = 16.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(NetworkSegmentGap),
    ) {
        Text(
            text = letter,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        if (showNetworks) {
            for (label in listOf(Res.string.title_wifi, Res.string.title_mobile)) {
                Text(
                    text = stringResource(label),
                    modifier = Modifier.width(NetworkSegmentWidth),
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
}

@Composable
internal fun RuleCard(
    rule: FirewallRule,
    isSelected: Boolean = false,
    position: GroupPosition,
    searchQuery: String,
    onToggleWifi: () -> Unit,
    onToggleMobile: () -> Unit,
    onClick: () -> Unit,
) {
    // Keep the row's press/release interaction stable across selection changes.
    val interactionSource = remember { MutableInteractionSource() }
    val appName = rule.name ?: rule.packageName.orEmpty()
    // The toggle's state ("Allowed"/"Blocked") is announced separately as its stateDescription.
    val wifiDescription = stringResource(Res.string.title_wifi)
    val mobileDescription = stringResource(Res.string.title_mobile)
    val highlightColor = MaterialTheme.colorScheme.primary
    val highlightedAppName = remember(appName, searchQuery, highlightColor) {
        buildMatchHighlightedText(
            text = appName,
            query = searchQuery,
            highlightColor = highlightColor,
        )
    }

    val selectionTransition = updateTransition(
        targetState = isSelected,
        label = "ruleCardSelection",
    )
    val selectionAnimationSpec = spatialSpec<Dp>()
    val selectionColorAnimationSpec = effectsSpec<Color>()
    val selectedRadius = 28.dp
    val topRadius by selectionTransition.animateDp(
        transitionSpec = { selectionAnimationSpec },
        label = "ruleCardTopRadius",
    ) { selected ->
        if (selected) selectedRadius else position.topCorner
    }
    val bottomRadius by selectionTransition.animateDp(
        transitionSpec = { selectionAnimationSpec },
        label = "ruleCardBottomRadius",
    ) { selected ->
        if (selected) selectedRadius else position.bottomCorner
    }
    val cardShape = RoundedCornerShape(topRadius, topRadius, bottomRadius, bottomRadius)
    val selectedCardColor = MaterialTheme.colorScheme.secondaryContainer
    val unselectedCardColor = MaterialTheme.colorScheme.surfaceContainerLow
    val selectedContentColor = MaterialTheme.colorScheme.onSecondaryContainer
    val unselectedContentColor = MaterialTheme.colorScheme.onSurface
    val selectedBorderColor = MaterialTheme.colorScheme.primary
    val cardColor by selectionTransition.animateColor(
        transitionSpec = { selectionColorAnimationSpec },
        label = "ruleCardContainerColor",
    ) { selected ->
        if (selected) selectedCardColor else unselectedCardColor
    }
    val contentColor by selectionTransition.animateColor(
        transitionSpec = { selectionColorAnimationSpec },
        label = "ruleCardContentColor",
    ) { selected ->
        if (selected) selectedContentColor else unselectedContentColor
    }
    val selectionBorderColor by selectionTransition.animateColor(
        transitionSpec = { selectionColorAnimationSpec },
        label = "ruleCardBorderColor",
    ) { selected ->
        selectedBorderColor.copy(alpha = if (selected) 1f else 0f)
    }
    val selectionBorderWidth by selectionTransition.animateDp(
        transitionSpec = { selectionAnimationSpec },
        label = "ruleCardBorderWidth",
    ) { selected ->
        if (selected) 2.dp else 0.dp
    }

    Surface(
        shape = cardShape,
        color = cardColor,
        border = BorderStroke(
            width = selectionBorderWidth,
            color = selectionBorderColor,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(
                top = if (position == GroupPosition.First || position == GroupPosition.Single) 0.dp else 2.dp,
            )
            .semantics { selected = isSelected },
    ) {
        Row(
            modifier = Modifier
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(),
                    role = Role.Button,
                    onClick = onClick,
                )
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppIcon(
                packageName = rule.packageName,
                size = 40.dp,
                cornerRadius = 12.dp,
            )

            // App name + status
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = highlightedAppName,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        color = contentColor,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // One connected button group: two segments share a single pill silhouette (round outer
            // corners, small inner corners, a 2dp seam). A blocked network fills its whole segment.
            if (rule.networkRuleState == NetworkRuleState.Paused) {
                Text(
                    text = stringResource(Res.string.rules_paused),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(NetworkSegmentGap)) {
                    NetworkToggleSegment(
                        blocked = rule.wifi_blocked,
                        leading = true,
                        allowedIcon = MaterialSymbols.Filled.Wifi,
                        blockedIcon = MaterialSymbols.Filled.WifiOff,
                        contentDescription = wifiDescription,
                        onToggle = onToggleWifi,
                    )
                    NetworkToggleSegment(
                        blocked = rule.other_blocked,
                        leading = false,
                        allowedIcon = MaterialSymbols.Outlined.MobiledataArrows,
                        blockedIcon = MaterialSymbols.Outlined.MobiledataOff,
                        contentDescription = mobileDescription,
                        onToggle = onToggleMobile,
                    )
                }
            }
        }
    }
}

private val NetworkSegmentWidth = 52.dp
private val NetworkSegmentHeight = 40.dp
private val NetworkSegmentGap = 2.dp
// Material's connected button group: 8dp inner corners (ShapeDefaults.Small), 4dp while pressed.
private val NetworkSegmentInnerCorner = 8.dp
// Blocked rounds fully into its own pill, Material 3 Expressive's cue for a chosen segment.
private val NetworkSegmentBlockedInnerCorner = NetworkSegmentHeight / 2
private val NetworkSegmentPressedInnerCorner = 4.dp

/**
 * One half of the Wi-Fi/mobile button group. Allowed is a quiet tonal segment; blocked fills the
 * segment with the error container and rounds it into a full pill. Colors cross-fade, the inner
 * corners open when blocked and tighten on press. The visual is 52x40dp; Material's
 * minimum interactive size keeps the touch target at least 48dp.
 */
@Composable
private fun NetworkToggleSegment(
    blocked: Boolean,
    leading: Boolean,
    allowedIcon: MaterialIcon,
    blockedIcon: MaterialIcon,
    contentDescription: String,
    onToggle: () -> Unit,
) {
    val motion = LocalMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val outer = NetworkSegmentHeight / 2
    // Allowed halves share one pill with small inner corners; a blocked half opens into a pill of its
    // own, so blocking reads in the shape as well as the color. A press tightens the corners.
    val innerTarget = when {
        isPressed -> NetworkSegmentPressedInnerCorner
        blocked -> NetworkSegmentBlockedInnerCorner
        else -> NetworkSegmentInnerCorner
    }
    val inner by animateDpAsState(
        targetValue = innerTarget,
        animationSpec = if (motion.reducedMotion) snap() else spring(dampingRatio = 0.7f, stiffness = 700f),
        label = "networkSegmentInnerCorner",
    )
    val containerColor by animateColorAsState(
        targetValue = if (blocked) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        animationSpec = effectsSpec(),
        label = "networkSegmentContainer",
    )
    val allowedIconTint = if (blocked) {
        MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.44f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val blockedIconTint = if (blocked) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val shape = if (leading) {
        RoundedCornerShape(topStart = outer, bottomStart = outer, topEnd = inner, bottomEnd = inner)
    } else {
        RoundedCornerShape(topStart = inner, bottomStart = inner, topEnd = outer, bottomEnd = outer)
    }
    val stateLabel = stringResource(
        if (blocked) Res.string.menu_traffic_blocked else Res.string.menu_traffic_allowed,
    )
    Surface(
        checked = !blocked,
        onCheckedChange = { onToggle() },
        interactionSource = interactionSource,
        shape = shape,
        color = containerColor,
        modifier = Modifier
            .size(width = NetworkSegmentWidth, height = NetworkSegmentHeight)
            .semantics {
                role = Role.Switch
                stateDescription = stateLabel
            },
    ) {
        Box(contentAlignment = Alignment.Center) {
            DiagonalWipeIcon(
                blocked = blocked,
                allowedIcon = allowedIcon,
                blockedIcon = blockedIcon,
                allowedTint = allowedIconTint,
                blockedTint = blockedIconTint,
                contentDescription = contentDescription,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

internal fun matchesAppQuery(rule: FirewallRule, query: String): Boolean {
    if (query.isBlank()) return true
    val appName = rule.name ?: rule.packageName.orEmpty()
    val packageName = rule.packageName.orEmpty()
    return findSubsequenceMatchIndices(appName, query) != null ||
            findSubsequenceMatchIndices(packageName, query) != null
}

private fun buildMatchHighlightedText(
    text: String,
    query: String,
    highlightColor: androidx.compose.ui.graphics.Color,
): AnnotatedString {
    val matchedIndices = findSubsequenceMatchIndices(text, query) ?: return AnnotatedString(text)
    if (matchedIndices.isEmpty()) return AnnotatedString(text)

    return buildAnnotatedString {
        text.forEachIndexed { index, c ->
            if (index in matchedIndices) {
                withStyle(SpanStyle(color = highlightColor)) {
                    append(c)
                }
            } else {
                append(c)
            }
        }
    }
}

private fun findSubsequenceMatchIndices(text: String, query: String): Set<Int>? {
    if (query.isBlank()) return emptySet()

    val normalizedQuery = query.filterNot(Char::isWhitespace)
    if (normalizedQuery.isEmpty()) return emptySet()

    val matched = mutableSetOf<Int>()
    var qIndex = 0
    for (i in text.indices) {
        if (qIndex >= normalizedQuery.length) break
        if (text[i].equals(normalizedQuery[qIndex], ignoreCase = true)) {
            matched.add(i)
            qIndex++
        }
    }

    return if (qIndex == normalizedQuery.length) matched else null
}
