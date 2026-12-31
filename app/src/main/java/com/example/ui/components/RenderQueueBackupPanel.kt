package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.BackupRecord
import com.example.core.ExportCodec
import com.example.core.ExportResolution
import com.example.core.JobPriority
import com.example.core.RenderBackend
import com.example.core.RenderJobStatus
import com.example.ui.StudioUiState
import com.example.ui.theme.MonoTextStyles
import com.example.ui.theme.StudioTheme

@Composable
fun RenderQueueBackupPanel(
    state: StudioUiState,
    onProbeGpu: () -> Unit,
    onSetRenderBackend: (RenderBackend) -> Unit,
    onEnqueueRenderJob: (ExportCodec, ExportResolution, Int, Int, JobPriority) -> Unit,
    onStartNextJob: () -> Unit,
    onTogglePauseJob: () -> Unit,
    onCancelJob: (String) -> Unit,
    onCreateBackup: () -> Unit,
    onRestoreBackup: (BackupRecord) -> Unit,
    onRunAssetAudit: () -> Unit,
    onExportArchiveZip: () -> Unit,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = StudioTheme.colors
    var codec by remember { mutableStateOf(ExportCodec.H264) }
    var res by remember { mutableStateOf(ExportResolution.RES_720P) }
    var fps by remember { mutableIntStateOf(30) }
    var bitrateMbps by remember { mutableIntStateOf(8) }
    var priority by remember { mutableStateOf(JobPriority.NORMAL) }
    val gpu = state.gpuCapabilities

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(c.panel)
            .border(0.5.dp, c.border)
    ) {
        PanelHeaderBar(title = "Render & Backup (46–49)", accentColor = c.live) {
            StudioIconButton(
                icon = Icons.Default.Close,
                contentDescription = "Collapse panel",
                onClick = onCollapse,
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // ── STEP 46: GPU & ENCODER PROBE ───────────────────────────
            SimSectionCard(title = "GPU & HARDWARE CODECS", accent = c.live) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(gpu.rendererName, color = c.textPrimary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    StudioActionChip(text = "Probe", selected = false, onClick = onProbeGpu, accentColor = c.live)
                }
                Text("${gpu.glVersion} • MaxTex ${gpu.maxTextureSize}px • H.264:${if (gpu.supportsH264Encode) "YES" else "NO"} H.265:${if (gpu.supportsH265Encode) "YES" else "NO"}", color = c.textMuted, style = MonoTextStyles.micro)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    RenderBackend.entries.forEach { rb ->
                        StudioActionChip(
                            text = rb.label,
                            selected = state.project.renderBackend == rb,
                            onClick = { onSetRenderBackend(rb) },
                            accentColor = c.live,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // ── STEP 48: MP4 EXPORT CONFIG ─────────────────────────────
            SimSectionCard(title = "MP4 VIDEO EXPORT", accent = c.playhead) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    ExportCodec.entries.forEach { ec ->
                        StudioActionChip(text = ec.label, selected = codec == ec, onClick = { codec = ec }, accentColor = c.playhead, modifier = Modifier.weight(1f))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    ExportResolution.entries.forEach { r ->
                        StudioActionChip(text = r.label, selected = res == r, onClick = { res = r }, accentColor = c.playhead, modifier = Modifier.weight(1f))
                    }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    listOf(24, 25, 30, 60).forEach { f ->
                        StudioActionChip(text = "${f}fps", selected = fps == f, onClick = { fps = f })
                    }
                }
                TrackSliderRow("Bitrate (Mbps)", bitrateMbps.toFloat(), 2f..32f) { bitrateMbps = it.toInt() }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    JobPriority.entries.forEach { p ->
                        StudioActionChip(text = p.label, selected = priority == p, onClick = { priority = p }, modifier = Modifier.weight(1f))
                    }
                }
                StudioActionChip(
                    text = "+ Add MP4 Job to Queue",
                    selected = true,
                    onClick = { onEnqueueRenderJob(codec, res, fps, bitrateMbps, priority) },
                    accentColor = c.playhead,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "enqueue_mp4_job_btn",
                )
                Text("Real MediaCodec + MediaMuxer MP4 export (video-only stream; AAC audio muxing not yet added).", color = c.textMuted, fontSize = 9.sp)
            }

            // ── STEP 47: RENDER QUEUE ──────────────────────────────────
            SimSectionCard(title = "RENDER QUEUE (${state.renderQueue.size})", accent = c.audio) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    StudioToolButton(
                        icon = Icons.Default.PlayArrow,
                        contentDescription = "Run next queued job",
                        label = "Run Next",
                        onClick = onStartNextJob,
                        accentColor = c.live,
                        modifier = Modifier.weight(1f),
                    )
                    StudioToolButton(
                        icon = Icons.Default.Pause,
                        contentDescription = "Pause or resume active export",
                        label = if (state.exportPaused) "Resume" else "Pause",
                        onClick = onTogglePauseJob,
                        active = state.exportPaused,
                        accentColor = c.audio,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (state.renderQueue.isEmpty()) {
                    Text("Queue is empty.", color = c.textMuted, fontSize = 9.sp)
                } else {
                    state.renderQueue.forEach { job ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(c.control, RoundedCornerShape(2.dp))
                                .border(0.5.dp, c.border, RoundedCornerShape(2.dp))
                                .padding(5.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(job.outputName, color = c.textPrimary, fontSize = 10.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                StudioTextBadge(
                                    text = job.status.label.uppercase(),
                                    color = when (job.status) {
                                        RenderJobStatus.DONE -> c.live
                                        RenderJobStatus.FAILED -> c.danger
                                        RenderJobStatus.RUNNING -> c.playhead
                                        RenderJobStatus.PAUSED -> c.audio
                                        else -> c.textSecondary
                                    },
                                )
                                if (job.status == RenderJobStatus.QUEUED || job.status == RenderJobStatus.RUNNING || job.status == RenderJobStatus.PAUSED) {
                                    StudioIconButton(icon = Icons.Default.Stop, contentDescription = "Cancel job", onClick = { onCancelJob(job.id) }, tintOverride = c.danger)
                                }
                            }
                            Text("${job.codec.label} • ${job.resolution.label} @ ${job.fps}fps • ${job.priority.label}", color = c.textMuted, style = MonoTextStyles.micro)
                            if (job.status == RenderJobStatus.RUNNING || job.status == RenderJobStatus.PAUSED) {
                                LinearProgressIndicator(progress = { job.progress }, modifier = Modifier.fillMaxWidth().height(3.dp), color = c.playhead, trackColor = c.void)
                            }
                            job.errorMessage?.let { Text(it, color = c.danger, fontSize = 9.sp) }
                            job.outputPath?.let { Text("Saved: ${it.substringAfterLast('/')}", color = c.live, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        }
                    }
                }
            }

            // ── STEP 49: BACKUP, RESTORE, HEALTH & ARCHIVE ─────────────
            SimSectionCard(title = "BACKUPS & ASSET HEALTH", accent = Color(0xFF94A3B8)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    StudioActionChip(text = "Backup Now", selected = false, onClick = onCreateBackup, accentColor = c.live, modifier = Modifier.weight(1f), testTag = "backup_now_btn")
                    StudioActionChip(text = "Export .nxarchive", selected = false, onClick = onExportArchiveZip, accentColor = c.playhead, modifier = Modifier.weight(1f))
                }
                StudioActionChip(text = "Scan Asset Health", selected = false, onClick = onRunAssetAudit, modifier = Modifier.fillMaxWidth(), testTag = "scan_asset_health_btn")
                if (state.assetHealthIssues.isNotEmpty()) {
                    state.assetHealthIssues.forEach { iss ->
                        Text("• ${iss.assetName}: ${iss.reason}", color = c.danger, fontSize = 9.sp)
                    }
                }
                state.backups.take(4).forEach { bk ->
                    Row(
                        modifier = Modifier.fillMaxWidth().background(c.control, RoundedCornerShape(2.dp)).padding(horizontal = 5.dp, vertical = 3.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${bk.filename.take(20)} (${bk.sizeBytes / 1024}KB)", color = c.textSecondary, style = MonoTextStyles.micro, modifier = Modifier.weight(1f))
                        StudioActionChip(text = "Restore", selected = false, onClick = { onRestoreBackup(bk) }, accentColor = c.audio)
                    }
                }
            }
        }
    }
}
