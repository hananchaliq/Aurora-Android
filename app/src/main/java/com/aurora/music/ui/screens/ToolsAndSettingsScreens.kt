package com.aurora.music.ui.screens

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.aurora.music.model.AudioEQPreset
import com.aurora.music.model.AudioEffectTemplate
import com.aurora.music.model.AudioToneFilterMode
import com.aurora.music.model.ListenMode
import com.aurora.music.model.PlaybackMoodPreset
import com.aurora.music.model.Track
import com.aurora.music.player.AuroraUiState
import com.aurora.music.player.AuroraViewModel
import com.aurora.music.ui.components.LiquidLoupePhysics
import com.aurora.music.ui.theme.AuroraColors
import com.aurora.music.ui.theme.AuroraHairlineDivider
import com.aurora.music.ui.theme.AuroraSlider
import com.aurora.music.ui.theme.AuroraSwitch
import com.aurora.music.ui.theme.TabularTextStyle
import com.aurora.music.ui.theme.auroraTactileClickable
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Flagship Poster 3D & Story Studio entry point — 100% 1:1 with iOS `LyricStoryCardSheet.swift`
 * (removed all 12 legacy templates so every user gets the clean 3-tab 3D AI Depth Studio!).
 */
@Composable
fun PosterStudioScreen(
    track: Track,
    vm: AuroraViewModel,
    onClose: () -> Unit,
) {
    DepthPosterStudioContent(
        initialTrack = track,
        vm = vm,
        onClose = onClose,
    )
}

// ============================================================================
// AUDIO & TEMPO FX (1:1 Port of iOS `AudioFXControlView`)
// ============================================================================

@Composable
fun AudioFXScreen(state: AuroraUiState, vm: AuroraViewModel, onClose: () -> Unit) {
    val bandLabels = listOf("60Hz", "230Hz", "910Hz", "3.6kHz", "14kHz")

    Column(modifier = Modifier.fillMaxSize().background(AuroraColors.ObsidianBg)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Audio & Tempo FX", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp)
            Text(
                text = "Selesai",
                color = AuroraColors.Cyan,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onClose)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 44.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // 1. 12 Auralys-Style Audio Effect Templates (2-Column White Active / Obsidian Inactive Grid)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.AutoAwesome, null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Text("Template Efek Audio", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        }
                        Text("${AudioEffectTemplate.entries.size} preset DSP", color = AuroraColors.TextSecondary, fontSize = 12.sp)
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        AudioEffectTemplate.entries.chunked(2).forEach { pair ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                pair.forEach { tpl ->
                                    val active = state.effectTemplate == tpl
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .auroraTactileClickable(pressedScale = 0.96f) { vm.applyEffectTemplate(tpl) }
                                            .clip(RoundedCornerShape(15.dp))
                                            .background(if (active) Color.White else AuroraColors.Surface)
                                            .border(
                                                0.7.dp,
                                                if (active) Color.Transparent else AuroraColors.HairlineBorder,
                                                RoundedCornerShape(15.dp),
                                            )
                                            .padding(horizontal = 13.dp, vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Text(
                                            text = tpl.label,
                                            color = if (active) Color.Black else Color.White,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = tpl.subtitle,
                                            color = if (active) Color.Black.copy(alpha = 0.68f) else AuroraColors.TextSecondary,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            // 2. Live 8D Spatial Audio + Reverb + Tone Filter DSP Card
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(AuroraColors.Surface)
                        .border(0.7.dp, AuroraColors.HairlineBorder, RoundedCornerShape(18.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("8D Spatial Audio (360° L↔R)", color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                            Text("Rotasi audio ruang 360° real-time (paling terasa dengan headphone/earphone).", color = AuroraColors.TextSecondary, fontSize = 11.sp, lineHeight = 14.sp)
                        }
                        AuroraSwitch(checked = state.spatial8DEnabled, onCheckedChange = { vm.setSpatial8D(it) })
                    }

                    AuroraHairlineDivider()

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Kedalaman Reverb / Gema", color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                        Text("${(state.reverbWet * 100).roundToInt()}%", color = AuroraColors.Cyan, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                    AuroraSlider(
                        value = state.reverbWet,
                        valueRange = 0f..0.85f,
                        onValueChange = { vm.setReverbWet(it) },
                        activeTrackColor = AuroraColors.Cyan,
                    )

                    AuroraHairlineDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Filter Karakter", color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AudioToneFilterMode.entries.forEach { mode ->
                                val active = state.toneFilterMode == mode
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (active) Color.White else AuroraColors.Elevated)
                                        .clickable { vm.setToneFilterMode(mode) }
                                        .padding(horizontal = 11.dp, vertical = 6.dp),
                                ) {
                                    Text(mode.label, color = if (active) Color.Black else Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // 3. Preset Cepat (Slowed / Sped Up) 2-Column Grid
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Preset Cepat (Slowed / Sped Up)", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        PlaybackMoodPreset.entries.chunked(2).forEach { pair ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                pair.forEach { mood ->
                                    val isActive = abs(state.playbackRate - mood.rate) < 0.02f && state.pitchShiftWithSpeed == mood.pitchShift
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .auroraTactileClickable(pressedScale = 0.96f) { vm.setMoodPreset(mood) }
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(if (isActive) Color.White else AuroraColors.Surface)
                                            .padding(vertical = 14.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Text(mood.label, color = if (isActive) Color.Black else Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                        Text(
                                            String.format(Locale.US, "%.2fx", mood.rate),
                                            color = if (isActive) Color.Black.copy(alpha = 0.72f) else AuroraColors.TextSecondary,
                                            fontSize = 11.5.sp,
                                        )
                                    }
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            // 4. Fine Tempo & Varispeed Pitch Card
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(AuroraColors.Surface)
                        .border(0.7.dp, AuroraColors.HairlineBorder, RoundedCornerShape(18.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Kecepatan (Tempo)", color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                        Text(String.format(Locale.US, "%.2fx", state.playbackRate), color = AuroraColors.Cyan, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                    AuroraSlider(
                        value = state.playbackRate,
                        valueRange = 0.65f..1.50f,
                        onValueChange = { vm.setPlaybackRate(it) },
                        activeTrackColor = AuroraColors.Cyan,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Ubah Pitch Mengikuti Speed (Varispeed)", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text("Aktifkan agar mode Slowed / Sped Up terdengar autentik seperti versi viral.", color = AuroraColors.TextSecondary, fontSize = 11.sp)
                        }
                        AuroraSwitch(checked = state.pitchShiftWithSpeed, onCheckedChange = { vm.setPitchShift(it) })
                    }
                }
            }

            // 5. 5-Band Equalizer & Headphone Profiles Card
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(AuroraColors.Surface)
                        .border(0.7.dp, AuroraColors.HairlineBorder, RoundedCornerShape(18.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Ekualiser 5-Band", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text(state.eqPreset.label, color = AuroraColors.Cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(AudioEQPreset.entries.filter { it != AudioEQPreset.CUSTOM }) { preset ->
                            val active = state.eqPreset == preset
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (active) Color.White else AuroraColors.Elevated)
                                    .clickable { vm.setEqPreset(preset) }
                                    .padding(horizontal = 13.dp, vertical = 8.dp),
                            ) {
                                Text(preset.label, color = if (active) Color.Black else Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    state.eqBandsDb.forEachIndexed { idx, db ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(bandLabels[idx], color = AuroraColors.TextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.size(width = 46.dp, height = 18.dp))
                            Box(modifier = Modifier.weight(1f)) {
                                AuroraSlider(
                                    value = db,
                                    valueRange = -10f..10f,
                                    onValueChange = { vm.setEqBand(idx, it) },
                                    activeTrackColor = AuroraColors.Cyan,
                                )
                            }
                            Text(String.format(Locale.US, "%+.1f", db), color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // 6. Crossfade, Dynamic Island, SponsorBlock & Lyrics Timing Offset Card
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(AuroraColors.Surface)
                        .border(0.7.dp, AuroraColors.HairlineBorder, RoundedCornerShape(18.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Crossfade Transisi Lagu", color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
                        Text(if (state.crossfadeSeconds < 1) "Mati" else "${state.crossfadeSeconds} dtk", color = AuroraColors.Cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    AuroraSlider(
                        value = state.crossfadeSeconds.toFloat(),
                        valueRange = 0f..8f,
                        steps = 7,
                        onValueChange = { vm.setCrossfadeSeconds(it.roundToInt()) },
                        activeTrackColor = AuroraColors.Cyan,
                    )

                    AuroraHairlineDivider()

                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("SponsorBlock (Lewati Non-Musik)", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text("Otomatis melompati segmen sponsor dan intro non-musik.", color = AuroraColors.TextSecondary, fontSize = 11.sp)
                        }
                        AuroraSwitch(checked = state.sponsorBlockEnabled, onCheckedChange = { vm.setSponsorBlockEnabled(it) })
                    }

                    AuroraHairlineDivider()

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Sinkronisasi Timing Lirik", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text(String.format(Locale.US, "%+.1f dtk", state.lyricsTimingOffsetSeconds), color = AuroraColors.Cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    AuroraSlider(
                        value = state.lyricsTimingOffsetSeconds,
                        valueRange = -2.0f..2.0f,
                        onValueChange = { vm.setLyricsTimingOffset(it) },
                        activeTrackColor = AuroraColors.Cyan,
                    )
                }
            }
        }
    }
}

// ============================================================================
// LIQUID GLASS SETTINGS (1:1 Port of iOS `LiquidGlassSettingsView.swift`)
// Renders ABOVE the live Floating Liquid Glass NavBar so every slider previews live!
// ============================================================================

@Composable
fun LiquidGlassSettingsScreen(state: AuroraUiState, vm: AuroraViewModel, onClose: () -> Unit) {
    val cfg = state.liquidGlass
    val defaultLabels = listOf("Beranda", "Cari", "Pustaka", "Kamu")
    val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding().value
    val margin = LiquidLoupePhysics.bottomMarginDp(navInset)
    val bottomClearance = if (state.currentTrack != null) {
        (margin + LiquidLoupePhysics.BAR_HEIGHT_DP + LiquidLoupePhysics.DOCK_GAP_DP + LiquidLoupePhysics.MINI_HEIGHT_DP + 24f).dp
    } else {
        (margin + LiquidLoupePhysics.BAR_HEIGHT_DP + 24f).dp
    }

    Column(modifier = Modifier.fillMaxSize().background(AuroraColors.ObsidianBg)) {
        // Exact iOS `04_liquid_settings.png` Top Bar: Circular `<` Chevron Left + Centered "Liquid Glass" Title!
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(40.dp)
                    .auroraTactileClickable(pressedScale = 0.90f, onClick = onClose)
                    .clip(CircleShape)
                    .background(AuroraColors.Surface)
                    .border(0.7.dp, AuroraColors.HairlineBorder, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Kembali", tint = Color.White, modifier = Modifier.size(24.dp))
            }
            Text(
                text = "Liquid Glass",
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = bottomClearance),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item {
                Text(
                    text = "Tahan dan geser bilah navigasi di bawah untuk merasakan refraksi lensa secara langsung.",
                    color = AuroraColors.TextSecondary,
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                )
            }

            // Mode Toggles Card
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(AuroraColors.Surface),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Tampilkan Lensa Terus (Preview)", color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                        AuroraSwitch(
                            checked = cfg.alwaysShowLens,
                            activeColor = AuroraColors.SwitchGreen,
                            onCheckedChange = { b -> vm.updateLiquidGlass { it.copy(alwaysShowLens = b) } },
                        )
                    }
                    AuroraHairlineDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Mode Terang (Light Glass)", color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                        AuroraSwitch(
                            checked = cfg.overLight,
                            activeColor = AuroraColors.SwitchGreen,
                            onCheckedChange = { b -> vm.updateLiquidGlass { it.copy(overLight = b) } },
                        )
                    }
                }
            }

            // Optik Liquid Loupe Card
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(AuroraColors.Surface)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "OPTIK LIQUID LOUPE",
                        color = AuroraColors.TextSecondary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                    )

                    GlassSliderRow("Refraksi Kaca (Liquid Bend)", "${cfg.refraction.roundToInt()}", cfg.refraction, 0f..65f) { v ->
                        vm.updateLiquidGlass { it.copy(refraction = v) }
                    }
                    GlassSliderRow("Chromatic Aberration (RGB)", "${cfg.chromatic.roundToInt()}", cfg.chromatic, 0f..28f) { v ->
                        vm.updateLiquidGlass { it.copy(chromatic = v) }
                    }
                    GlassSliderRow("Lebar Bezel Kaca", "${cfg.bezelWidth.roundToInt()}%", cfg.bezelWidth, 20f..75f) { v ->
                        vm.updateLiquidGlass { it.copy(bezelWidth = v) }
                    }
                    GlassSliderRow("Blur Navbar", "${cfg.barBlur.roundToInt()}px", cfg.barBlur, 0f..36f) { v ->
                        vm.updateLiquidGlass { it.copy(barBlur = v) }
                    }
                    GlassSliderRow("Tint Opacity Navbar", "${cfg.tintOpacity.roundToInt()}%", cfg.tintOpacity, 10f..80f) { v ->
                        vm.updateLiquidGlass { it.copy(tintOpacity = v) }
                    }
                    GlassSliderRow("Saturation", "${cfg.saturation.roundToInt()}%", cfg.saturation, 100f..220f) { v ->
                        vm.updateLiquidGlass { it.copy(saturation = v) }
                    }
                    GlassSliderRow("Ukuran Keluar Lensa (Pop)", String.format(Locale.US, "%.2fx", cfg.loupePop), cfg.loupePop, 0.95f..1.25f) { v ->
                        vm.updateLiquidGlass { it.copy(loupePop = v) }
                    }
                    GlassSliderRow("Elastisitas Jelly Motion", String.format(Locale.US, "%.2f", cfg.jelly), cfg.jelly, 0f..2.0f) { v ->
                        vm.updateLiquidGlass { it.copy(jelly = v) }
                    }
                }
            }

            // Label Navigasi 2×2 Editable Grid (Exact iOS LiquidGlassSettingsView!)
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(AuroraColors.Surface)
                        .border(0.7.dp, AuroraColors.HairlineBorder, RoundedCornerShape(18.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "LABEL NAVIGASI",
                        color = AuroraColors.TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.9.sp,
                    )
                    listOf(0 to 1, 2 to 3).forEach { (a, b) ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            listOf(a, b).forEach { idx ->
                                val cur = cfg.labels.getOrNull(idx) ?: defaultLabels[idx]
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(AuroraColors.Elevated)
                                        .border(0.7.dp, AuroraColors.HairlineBorder, RoundedCornerShape(12.dp))
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                ) {
                                    BasicTextField(
                                        value = cur,
                                        onValueChange = { nv ->
                                            vm.updateLiquidGlass { old ->
                                                val list = old.labels.toMutableList()
                                                while (list.size < 4) list.add(defaultLabels[list.size])
                                                list[idx] = nv.take(14)
                                                old.copy(labels = list)
                                            }
                                        },
                                        singleLine = true,
                                        textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                                        cursorBrush = SolidColor(AuroraColors.Cyan),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Reset Default Button
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .auroraTactileClickable(pressedScale = 0.97f) { vm.resetLiquidGlass() }
                        .clip(RoundedCornerShape(16.dp))
                        .background(AuroraColors.Elevated)
                        .border(0.8.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Reset Default", color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun GlassSliderRow(
    title: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, color = Color.White.copy(alpha = 0.92f), fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(valueText, color = AuroraColors.TextSecondary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, style = TabularTextStyle)
        }
        AuroraSlider(value = value, valueRange = range, onValueChange = onChange, activeTrackColor = Color.White)
    }
}

// ============================================================================
// DENGAR BERSAMA — CROSS-OS ZERO-GAP (INTERNET ROOM + UNIFIED LAN WEBSOCKET)
// ============================================================================

@Composable
fun ListenTogetherScreen(state: AuroraUiState, vm: AuroraViewModel, onClose: () -> Unit) {
    val context = LocalContext.current
    val room = state.listenRoom
    var selectedMode by remember(room.isActive, room.mode) {
        mutableStateOf(if (room.isActive) room.mode else ListenMode.INTERNET)
    }
    var internetCode by remember { mutableStateOf(state.pendingDeepLinkRoomCode.orEmpty()) }
    var lanHostAddr by remember { mutableStateOf("") }
    var lanCode by remember { mutableStateOf("") }
    var copiedNotice by remember { mutableStateOf(false) }

    LaunchedEffect(state.pendingDeepLinkRoomCode) {
        val pending = state.pendingDeepLinkRoomCode
        if (!pending.isNullOrBlank()) {
            selectedMode = ListenMode.INTERNET
            internetCode = pending
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AuroraColors.ObsidianBg)
            .statusBarsPadding()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Rounded.Groups, null, tint = AuroraColors.Mint, modifier = Modifier.size(24.dp))
                Text("Dengar Bersama", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 22.sp)
            }
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(AuroraColors.Surface)
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Tutup", tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }

        // Mode Switcher: Internet (Default) | Wi-Fi LAN
        if (!room.isActive) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(AuroraColors.Surface)
                    .border(0.7.dp, AuroraColors.HairlineBorder, CircleShape)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ListenMode.entries.forEach { mode ->
                    val active = selectedMode == mode
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(if (active) Color.White else Color.Transparent)
                            .clickable { selectedMode = mode }
                            .padding(vertical = 9.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = if (mode == ListenMode.INTERNET) Icons.Rounded.Public else Icons.Rounded.Wifi,
                            contentDescription = null,
                            tint = if (active) Color.Black else AuroraColors.TextSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.size(6.dp))
                        Text(
                            text = if (mode == ListenMode.INTERNET) "Internet (Lintas OS)" else "Wi-Fi LAN",
                            color = if (active) Color.Black else AuroraColors.TextSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        Text(room.statusMessage, color = AuroraColors.TextSecondary, fontSize = 13.sp)

        // External Deep Link Confirmation Banner (safe 1-tap opt-in instead of hijacking active playback)
        val pendingInviteCode = state.pendingDeepLinkRoomCode
        if (!room.isActive && !pendingInviteCode.isNullOrBlank()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(AuroraColors.Surface)
                    .border(0.9.dp, AuroraColors.Cyan.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Undangan Ruang Dengar Bersama", color = AuroraColors.Cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Kamu diundang bergabung ke ruang $pendingInviteCode. Konfirmasi untuk menyinkronkan pemutaranmu dengan host.",
                    color = Color.White,
                    fontSize = 13.5.sp,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .auroraTactileClickable(pressedScale = 0.95f) { vm.dismissPendingDeepLinkRoom() }
                            .clip(CircleShape)
                            .background(AuroraColors.Elevated)
                            .padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Batal", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1.6f)
                            .auroraTactileClickable(pressedScale = 0.95f) { vm.confirmJoinDeepLinkRoom() }
                            .clip(CircleShape)
                            .background(Color.White)
                            .padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Gabung Ruang $pendingInviteCode", color = Color.Black, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        if (room.isActive) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(AuroraColors.Surface)
                    .border(0.75.dp, AuroraColors.Cyan.copy(alpha = 0.30f), RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (room.mode == ListenMode.INTERNET) "INTERNET • ZERO-GAP" else "LAN WEBSOCKET",
                        color = AuroraColors.Mint,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                    )
                    Text(
                        text = if (room.isHost) "HOST" else "PENDENGAR",
                        color = AuroraColors.Cyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }

                Text(
                    text = room.roomCode,
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 28.sp,
                    letterSpacing = 1.4.sp,
                )

                if (room.shareUrl.isNotBlank()) {
                    Text(
                        text = room.shareUrl,
                        color = AuroraColors.Cyan,
                        fontSize = 12.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else if (room.hostAddress.isNotBlank()) {
                    Text("Alamat LAN: ws://${room.hostAddress}", color = Color.White, fontSize = 13.sp)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Pendengar Aktif: ${room.peersCount}",
                        color = AuroraColors.Mint,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = TabularTextStyle,
                    )
                    if (!room.isHost && room.mode == ListenMode.INTERNET) {
                        Text(
                            text = "Tersinkron",
                            color = AuroraColors.TextSecondary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }

                if (room.mode == ListenMode.INTERNET && room.shareUrl.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .auroraTactileClickable(pressedScale = 0.95f) {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("Aurora Listen Room", room.shareUrl))
                                    copiedNotice = true
                                    vm.showActionToast("Link ruang ${room.roomCode} disalin!")
                                }
                                .clip(CircleShape)
                                .background(AuroraColors.Elevated)
                                .border(0.7.dp, AuroraColors.HairlineBorder, CircleShape)
                                .padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.ContentCopy, null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(if (copiedNotice) "Tersalin" else "Salin Link", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .auroraTactileClickable(pressedScale = 0.95f) {
                                    val shareText = "Ayo dengar musik bareng di Aurora! Kode: ${room.roomCode}\n${room.shareUrl}"
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, "Aurora Dengar Bersama (${room.roomCode})")
                                        putExtra(Intent.EXTRA_TEXT, shareText)
                                    }
                                    runCatching {
                                        context.startActivity(Intent.createChooser(sendIntent, "Bagikan Ruang Aurora"))
                                    }
                                }
                                .clip(CircleShape)
                                .background(Color.White)
                                .padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Share, null, tint = Color.Black, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Bagikan", color = Color.Black, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .auroraTactileClickable {
                        copiedNotice = false
                        vm.leaveListenRoom()
                    }
                    .clip(CircleShape)
                    .background(AuroraColors.Rose)
                    .padding(vertical = 13.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("Keluar Ruang", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
            }
        } else if (selectedMode == ListenMode.INTERNET) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .auroraTactileClickable { vm.hostInternetListenRoom() }
                    .clip(CircleShape)
                    .background(Color.White)
                    .padding(vertical = 13.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("Buat Ruang (AUR-XXXX)", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(AuroraColors.Surface)
                    .border(0.7.dp, AuroraColors.HairlineBorder, RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Gabung Ruang Internet (4G/5G/Wi-Fi)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(
                    "Mendukung sinkronisasi zero-gap Android ↔ iOS ↔ Windows cukup dengan kode atau tautan ruang.",
                    color = AuroraColors.TextSecondary,
                    fontSize = 12.sp,
                )
                DarkInputField(value = internetCode, placeholder = "Kode AUR-XXXX atau link aurora.naan.my.id/listen/...") {
                    internetCode = it
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .auroraTactileClickable(enabled = internetCode.isNotBlank()) {
                            vm.dismissPendingDeepLinkRoom()
                            vm.joinInternetListenRoom(internetCode)
                        }
                        .clip(CircleShape)
                        .background(if (internetCode.isNotBlank()) AuroraColors.Cyan else AuroraColors.Elevated)
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "Gabung Ruang",
                        color = if (internetCode.isNotBlank()) Color.Black else AuroraColors.TextTertiary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                    )
                }
            }
        } else {
            // Mode 2: Unified LAN WebSocket (`ws://<ip>:41729`)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .auroraTactileClickable { vm.hostLanListenRoom() }
                    .clip(CircleShape)
                    .background(Color.White)
                    .padding(vertical = 13.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("Buat Host Wi-Fi LAN (Port 41729)", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(AuroraColors.Surface)
                    .border(0.7.dp, AuroraColors.HairlineBorder, RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Gabung Host LAN WebSocket (Windows / Android / iOS)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
                DarkInputField(value = lanHostAddr, placeholder = "IP Host (contoh: 192.168.1.5:41729)") { lanHostAddr = it }
                DarkInputField(value = lanCode, placeholder = "Kode Ruang (AUR-XXXX)") { lanCode = it.uppercase() }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .auroraTactileClickable(enabled = lanHostAddr.isNotBlank() && lanCode.isNotBlank()) {
                            vm.joinLanListenRoom(lanHostAddr, lanCode)
                        }
                        .clip(CircleShape)
                        .background(if (lanHostAddr.isNotBlank() && lanCode.isNotBlank()) AuroraColors.Cyan else AuroraColors.Elevated)
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "Gabung LAN WebSocket",
                        color = if (lanHostAddr.isNotBlank() && lanCode.isNotBlank()) Color.Black else AuroraColors.TextTertiary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                    )
                }
            }
        }
    }
}

// ============================================================================
// IMPOR SPOTIFY (Matte Obsidian iOS Style)
// ============================================================================

@Composable
fun SpotifyImporterScreen(state: AuroraUiState, vm: AuroraViewModel, onClose: () -> Unit) {
    var url by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AuroraColors.ObsidianBg)
            .statusBarsPadding()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Rounded.CloudDownload, null, tint = AuroraColors.SpotifyGreen, modifier = Modifier.size(24.dp))
                Text("Impor Playlist Spotify", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 21.sp)
            }
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(AuroraColors.Surface)
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Tutup", tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }

        Text("Tempel tautan playlist Spotify publik untuk mengimpor lagu ke pustaka Aurora bebas iklan.", color = AuroraColors.TextSecondary, fontSize = 13.sp)

        DarkInputField(value = url, placeholder = "https://open.spotify.com/playlist/...") { url = it }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .auroraTactileClickable(enabled = !state.isImportingSpotify && url.isNotBlank()) { vm.previewSpotify(url) }
                .clip(CircleShape)
                .background(if (url.isNotBlank()) Color.White else AuroraColors.Elevated)
                .padding(vertical = 13.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (state.isImportingSpotify) "Memproses..." else "Pratinjau Tautan Spotify",
                color = if (url.isNotBlank()) Color.Black else AuroraColors.TextTertiary,
                fontWeight = FontWeight.Bold,
                fontSize = 14.5.sp,
            )
        }

        state.spotifyStatus?.let { Text(it, color = AuroraColors.Mint, fontSize = 13.sp) }

        state.spotifyPreview?.let { preview ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .auroraTactileClickable(enabled = !state.isImportingSpotify) { vm.importSpotifyPreview() }
                    .clip(CircleShape)
                    .background(AuroraColors.SpotifyGreen)
                    .padding(vertical = 13.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("Impor ${preview.seeds.size} Lagu ke Aurora", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
            }
        }
    }
}

@Composable
private fun DarkInputField(
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(AuroraColors.Elevated)
            .border(0.7.dp, AuroraColors.HairlineBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 13.dp),
    ) {
        if (value.isEmpty()) {
            Text(placeholder, color = AuroraColors.TextTertiary, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
            cursorBrush = SolidColor(AuroraColors.Cyan),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

// ============================================================================
// GOOGLE / YOUTUBE MUSIC LOGIN WEBVIEW
// ============================================================================

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun GoogleLoginWebViewScreen(
    onCookiesCaptured: (String, String?) -> Unit,
    onClose: () -> Unit,
) {
    var captured by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.stopLoading()
            webViewRef?.destroy()
            webViewRef = null
        }
    }

    val allowedHosts = remember {
        listOf(
            "music.youtube.com",
            "youtube.com",
            "www.youtube.com",
            "accounts.google.com",
            "accounts.youtube.com",
            "consent.google.com",
            "consent.youtube.com",
            "myaccount.google.com",
            "google.com",
            "www.google.com",
        )
    }

    Column(modifier = Modifier.fillMaxSize().background(AuroraColors.ObsidianBg).statusBarsPadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Masuk YouTube Music", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(AuroraColors.Surface)
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Tutup", tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    webViewRef = this
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                            val uri = request?.url ?: return true
                            if (!uri.scheme.equals("https", ignoreCase = true)) return true
                            val host = uri.host?.lowercase().orEmpty()
                            val allowed = allowedHosts.any { host == it || host.endsWith(".$it") }
                            return !allowed
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            if (captured) return
                            val cookies = CookieManager.getInstance().getCookie("https://music.youtube.com").orEmpty()
                            if (cookies.contains("SAPISID=") || cookies.contains("__Secure-3PAPISID=")) {
                                captured = true
                                onCookiesCaptured(cookies, "Akun YouTube Music")
                            }
                        }
                    }
                    loadUrl("https://music.youtube.com")
                }
            },
        )
    }
}
