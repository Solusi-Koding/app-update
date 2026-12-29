package com.solusikoding.appupdate

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.solusikoding.glassui.component.ButtonKind
import com.solusikoding.glassui.component.InsetGroup
import com.solusikoding.glassui.component.SectionHeader
import com.solusikoding.glassui.component.Sheet
import com.solusikoding.glassui.component.Tone
import com.solusikoding.glassui.component.UiButton
import com.solusikoding.glassui.component.UiText
import com.solusikoding.glassui.component.UsageBar
import com.solusikoding.glassui.theme.Ui

/** Slides up once there is a release. Needs `OverlayHost` around the app. */
@Composable
fun UpdateSheet(updates: Updates, openUrl: (String) -> Unit = browser()) {
    val visible by updates.visible.collectAsState()
    val state by updates.updater.state.collectAsState()
    Sheet(
        state.release.takeIf { visible }, updates::hide, { updates.updater.strings.title(state.step) },
        footer = { UpdateButtons(updates.updater, state, openUrl) },
    ) { release -> UpdateDetails(updates.updater, state, release) }
}

/** Shown instead of the app when the installed version is no longer allowed. [logo] goes above the title. */
@Composable
fun UpdateRequiredScreen(updates: Updates, release: AppRelease, openUrl: (String) -> Unit = browser(), logo: @Composable () -> Unit = {}) {
    val strings = updates.updater.strings
    val state by updates.updater.state.collectAsState()
    Column(Modifier.fillMaxSize().background(Ui.colors.background).safeDrawingPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.weight(1f).widthIn(max = 480.dp).fillMaxWidth().verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
            logo()
            UiText(strings.title(state.step), style = Ui.type.largeTitle)
            UiText(strings.required, color = Ui.colors.textSecondary)
            UpdateDetails(updates.updater, state, release)
        }
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(top = 16.dp), Arrangement.spacedBy(8.dp)) { UpdateButtons(updates.updater, state, openUrl) }
    }
}

@Composable
private fun UpdateDetails(updater: Updater, state: UpdateState, release: AppRelease) {
    val strings = updater.strings
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        UiText(
            strings.versions(updater.versionName, release.version) + if (release.size > 0) ", ${strings.size(release.size)}" else "",
            Modifier.padding(horizontal = 8.dp), style = Ui.type.subhead, color = Ui.colors.textSecondary,
        )
        val text = when (state.step) {
            UpdateStep.Downloading -> if (release.size > 0) strings.progress(strings.size(state.downloaded), strings.size(release.size)) else strings.size(state.downloaded)
            UpdateStep.Ready -> strings.readyDetails
            UpdateStep.NeedsPermission -> strings.permissionDetails(updater.appName)
            UpdateStep.Installing -> strings.installingDetails
            UpdateStep.Failed -> state.problem
            else -> if (state.fraction > 0) strings.partlyDownloaded((state.fraction * 100).toInt()) else ""
        }
        if (state.step == UpdateStep.Downloading && release.size > 0) UsageBar(state.fraction, Tone.Accent, Modifier.padding(horizontal = 8.dp))
        if (text.isNotEmpty()) {
            UiText(
                text, Modifier.padding(horizontal = 8.dp).semantics { if (state.step != UpdateStep.Downloading) liveRegion = LiveRegionMode.Polite },
                color = if (state.step == UpdateStep.Failed) Ui.colors.danger else Ui.colors.text,
            )
        }
        if (release.notes.isNotBlank()) {
            SectionHeader(strings.whatsNew)
            InsetGroup { UiText(release.notes.trim(), Modifier.padding(16.dp), style = Ui.type.subhead) }
        }
    }
}

@Composable
private fun UpdateButtons(updater: Updater, state: UpdateState, openUrl: (String) -> Unit) {
    val strings = updater.strings
    val wide = Modifier.fillMaxWidth()
    when (state.step) {
        UpdateStep.Downloading -> UiButton(strings.pause, updater::pause, wide, ButtonKind.Tinted)
        UpdateStep.Ready -> UiButton(strings.install, updater::install, wide)
        UpdateStep.NeedsPermission -> UiButton(strings.openSettings, updater::openPermission, wide)
        UpdateStep.Installing -> UiButton(strings.openInstallerAgain, updater::install, wide, ButtonKind.Tinted)
        UpdateStep.Failed -> {
            UiButton(if (state.downloaded > 0) strings.resume else strings.retry, updater::download, wide)
            UiButton(strings.useBrowser, { state.release?.let { openUrl(it.url) } }, wide, ButtonKind.Plain)
        }
        else -> UiButton(if (state.downloaded > 0) strings.resumeDownload else strings.download, updater::download, wide)
    }
}

@Composable
private fun browser(): (String) -> Unit {
    val handler = LocalUriHandler.current
    // Without any browser on the phone the handler throws.
    return { url -> try { handler.openUri(url) } catch (_: IllegalArgumentException) { } }
}
