package com.bernaferrari.quietguard.ui.main

import com.bernaferrari.quietguard.ui.icons.MaterialSymbols
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bernaferrari.quietguard.platform.ProtectionState
import com.bernaferrari.quietguard.ui.theme.LocalMotion
import com.bernaferrari.quietguard.ui.theme.spacing
import com.bernaferrari.quietguard.ui.util.StatePlaceholder
import com.bernaferrari.quietguard.generated.resources.Res
import com.bernaferrari.quietguard.generated.resources.home_status_needs_attention_body
import com.bernaferrari.quietguard.generated.resources.home_status_off_body
import com.bernaferrari.quietguard.generated.resources.home_restricted_count
import com.bernaferrari.quietguard.generated.resources.home_blocked_today
import com.bernaferrari.quietguard.generated.resources.home_status_on_body
import com.bernaferrari.quietguard.generated.resources.home_status_paused_body
import com.bernaferrari.quietguard.generated.resources.home_status_updating_body
import com.bernaferrari.quietguard.generated.resources.menu_firewall
import com.bernaferrari.quietguard.generated.resources.status_disabled
import com.bernaferrari.quietguard.generated.resources.status_active
import com.bernaferrari.quietguard.generated.resources.status_needs_attention
import com.bernaferrari.quietguard.generated.resources.status_paused
import com.bernaferrari.quietguard.generated.resources.status_updating
import com.bernaferrari.quietguard.generated.resources.ui_home_hint
import com.bernaferrari.quietguard.generated.resources.ui_loading
import org.jetbrains.compose.resources.stringResource

import com.bernaferrari.quietguard.ui.icons.Icon
import com.bernaferrari.quietguard.ui.theme.effectsSpec
@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    onToggleEnabled: (Boolean) -> Unit,
) {
    val firewallState by viewModel.firewallState.collectAsStateWithLifecycle()
    val blockedToday by viewModel.blockedToday.collectAsStateWithLifecycle()
    val rules by viewModel.rulesUiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.ensureRulesLoaded() }
    val restrictedCount = remember(rules.data, rules.hasReceived) {
        if (rules.hasReceived) rules.data.count { it.isRestricted } else null
    }
    if (!firewallState.isReady) {
        StatePlaceholder(
            title = stringResource(Res.string.ui_loading),
            message = stringResource(Res.string.ui_home_hint),
            icon = MaterialSymbols.Filled.Shield,
            isLoading = true,
        )
        return
    }
    val uiState = firewallState.data
    val requested = uiState.requested
    val protection = uiState.protection
    val active = uiState.activelyProtected
    val motion = LocalMotion.current
    val backgroundProgress by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = tween(
            durationMillis = motion.durationSlow * 2,
            easing = FastOutSlowInEasing,
        ),
        label = "homeShaderColorProgress",
    )

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.surface,
    ) { padding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.Center,
        ) {
            FirewallStateShaderBackground(
                enabledProgress = backgroundProgress,
                modifier = Modifier.fillMaxSize(),
            )

            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = (maxHeight - 64.dp).coerceAtLeast(0.dp))
                    .padding(horizontal = 24.dp, vertical = 32.dp)
                    .widthIn(max = 560.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                StatusCard(
                    requested = requested,
                    protection = protection,
                    restrictedCount = restrictedCount,
                    blockedToday = blockedToday,
                    active = active,
                    onToggle = onToggleEnabled,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * Home hero: one large square toggle whose shape morphs from a soft square (off) to a
 * rotating 9-sided cookie (on). The morph needs a square box — stretching a 1:1 polygon
 * across a wide card distorts it into a lens.
 */
@Composable
private fun StatusCard(
    requested: Boolean,
    protection: ProtectionState,
    restrictedCount: Int?,
    blockedToday: Long?,
    active: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val motion = LocalMotion.current
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    val containerColor by animateColorAsState(
        targetValue = if (active) colors.primary else colors.surfaceContainerHigh,
        animationSpec = effectsSpec(),
        label = "heroContainer",
    )
    val iconTint by animateColorAsState(
        targetValue = if (active) colors.onPrimary else colors.onSurfaceVariant,
        animationSpec = effectsSpec(),
        label = "heroIcon",
    )
    // Halos bloom out from behind the core when protection turns on and fold back in when off.
    val haloProgress by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = if (motion.reducedMotion) {
            tween(0)
        } else {
            spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow)
        },
        label = "heroHalo",
    )
    val morphProgress = animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = if (motion.reducedMotion) {
            tween(0)
        } else {
            spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow)
        },
        label = "heroMorph",
    )
    val carrierRotation = remember { Animatable(0f) }
    LaunchedEffect(active, motion.reducedMotion) {
        if (active && !motion.reducedMotion) {
            while (true) {
                carrierRotation.animateTo(
                    targetValue = carrierRotation.value + 360f,
                    animationSpec = tween(
                        durationMillis = motion.durationSlow * 24,
                        easing = LinearEasing,
                    ),
                )
                if (carrierRotation.value > 10000f) {
                    carrierRotation.snapTo(carrierRotation.value % 360f)
                }
            }
        } else {
            // Settle on the nearest upright angle so the off state is never tilted.
            val normalized = ((carrierRotation.value % 360f) + 360f) % 360f
            val settleTarget = if (normalized > 180f) {
                carrierRotation.value + (360f - normalized)
            } else {
                carrierRotation.value - normalized
            }
            if (motion.reducedMotion) {
                carrierRotation.snapTo(settleTarget)
            } else {
                carrierRotation.animateTo(
                    targetValue = settleTarget,
                    animationSpec = tween(motion.durationMedium, easing = FastOutSlowInEasing),
                )
            }
            carrierRotation.snapTo(0f)
        }
    }
    val coreShape = rememberHeroCoreShape(morphProgress)
    val innerHaloShape = rememberHeroInnerHaloShape()
    val outerHaloShape = rememberHeroOuterHaloShape()
    val innerHaloColor = colors.primaryContainer
    val outerHaloColor = colors.tertiaryContainer

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
        label = "heroPress",
    )

    val statusLabel =
        stringResource(
            when (protection) {
                ProtectionState.Active -> Res.string.status_active
                ProtectionState.Updating -> Res.string.status_updating
                ProtectionState.Paused -> Res.string.status_paused
                ProtectionState.NeedsAttention -> Res.string.status_needs_attention
                ProtectionState.Off -> Res.string.status_disabled
            }
        )
    val statusBody =
        stringResource(
            when (protection) {
                ProtectionState.Active -> Res.string.home_status_on_body
                ProtectionState.Updating -> Res.string.home_status_updating_body
                ProtectionState.Paused -> Res.string.home_status_paused_body
                ProtectionState.NeedsAttention -> Res.string.home_status_needs_attention_body
                ProtectionState.Off -> Res.string.home_status_off_body
            }
        )
    val firewallLabel = stringResource(Res.string.menu_firewall)

    // The whole hero (shape, text, switch) is one toggle so screen readers hear a single control.
    Column(
        modifier = modifier
            .toggleable(
                value = requested,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Switch,
                onValueChange = onToggle,
            )
            .semantics {
                contentDescription = firewallLabel
                stateDescription = statusLabel
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(spacing.large),
    ) {
        Box(
            modifier = Modifier
                .size(244.dp)
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                },
            contentAlignment = Alignment.Center,
        ) {
            // Layered tonal shapes instead of an outline: the outer halo turns one way, the
            // inner one the other, and the core drifts between them.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val scale = 0.72f + 0.28f * haloProgress
                        scaleX = scale
                        scaleY = scale
                        alpha = haloProgress.coerceIn(0f, 1f) * 0.5f
                        rotationZ = -carrierRotation.value * 0.5f
                        shape = outerHaloShape
                        clip = true
                    }
                    .background(outerHaloColor),
            )
            Box(
                modifier = Modifier
                    .size(198.dp)
                    .graphicsLayer {
                        val scale = 0.78f + 0.22f * haloProgress
                        scaleX = scale
                        scaleY = scale
                        alpha = haloProgress.coerceIn(0f, 1f)
                        rotationZ = carrierRotation.value
                        shape = innerHaloShape
                        clip = true
                    }
                    .background(innerHaloColor),
            )
            Box(
                modifier = Modifier
                    .size(150.dp)
                    .graphicsLayer {
                        rotationZ = carrierRotation.value * 0.4f
                        shape = coreShape
                        clip = true
                    }
                    .background(containerColor)
                    .indication(interactionSource, ripple()),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon = if (active) MaterialSymbols.Filled.GppGood else MaterialSymbols.Outlined.Shield,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier
                        .size(56.dp)
                        .graphicsLayer { rotationZ = -carrierRotation.value * 0.4f },
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing.small),
        ) {
            Text(
                text = statusLabel,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Text(
                text = if (active && restrictedCount != null) {
                    stringResource(Res.string.home_restricted_count, restrictedCount)
                } else statusBody,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (blockedToday != null) {
                Text(
                    text = stringResource(Res.string.home_blocked_today, blockedToday.toString()),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.primary,
                    textAlign = TextAlign.Center,
                )
            }
        }

        Switch(
            checked = requested,
            onCheckedChange = null,
        )
    }
}
