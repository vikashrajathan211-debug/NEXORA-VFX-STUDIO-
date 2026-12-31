package com.example.engine

import com.example.core.EffectNode
import com.example.core.EffectType
import com.example.core.LayerKind
import com.example.core.LayerModel
import com.example.core.ProjectModel
import com.example.core.TransformState
import java.util.UUID

/**
 * Pure deterministic Layer & Compositing Engine.
 * Keeps layers synchronized with real timeline clips where linked.
 */
object LayerEngine {

    fun addLayer(
        project: ProjectModel,
        kind: LayerKind,
        name: String,
        textContent: String? = null,
        solidColorHex: Long? = null,
    ): Pair<ProjectModel, String?> {
        if (kind == LayerKind.GROUP) {
            val group = LayerModel(
                id = UUID.randomUUID().toString(),
                name = name.ifBlank { "Group ${project.layers.count { it.kind == LayerKind.GROUP } + 1}" },
                kind = LayerKind.GROUP,
                zOrder = (project.layers.maxOfOrNull { it.zOrder } ?: -1) + 1,
            )
            return project.copy(layers = project.layers + group) to group.id
        }

        val (updated, clip) = TimelineEngine.addProceduralLayerClip(
            project = project,
            kind = kind,
            name = name.ifBlank { "${kind.label} Layer" },
            startMs = project.playheadMs,
            durationMs = 4_000L,
            textContent = textContent,
            solidColorHex = solidColorHex,
        )
        val layerId = updated.layers.firstOrNull { it.linkedClipId == clip?.id }?.id
        return updated to layerId
    }

    fun deleteLayer(project: ProjectModel, layerId: String): ProjectModel {
        val target = project.layers.firstOrNull { it.id == layerId } ?: return project
        if (target.locked) return project
        // Ungroup children if deleting a group
        val remainingLayers = project.layers
            .filterNot { it.id == layerId }
            .map { if (it.parentGroupId == layerId) it.copy(parentGroupId = null) else it }
            .sortedBy { it.zOrder }
            .mapIndexed { idx, l -> l.copy(zOrder = idx) }
        val remainingClips = if (target.linkedClipId != null) {
            project.clips.filterNot { it.id == target.linkedClipId }
        } else {
            project.clips
        }
        return project.copy(layers = remainingLayers, clips = remainingClips)
    }

    fun renameLayer(project: ProjectModel, layerId: String, newName: String): ProjectModel {
        val clean = newName.trim().ifBlank { return project }
        val target = project.layers.firstOrNull { it.id == layerId } ?: return project
        return project.copy(
            layers = project.layers.map { if (it.id == layerId) it.copy(name = clean) else it },
            clips = project.clips.map { if (target.linkedClipId == it.id) it.copy(name = clean) else it },
        )
    }

    fun duplicateLayer(project: ProjectModel, layerId: String): Pair<ProjectModel, String?> {
        val src = project.layers.firstOrNull { it.id == layerId } ?: return project to null
        val newLayerId = UUID.randomUUID().toString()
        val linkedClip = src.linkedClipId?.let { cid -> project.clips.firstOrNull { it.id == cid } }
        val newClip = linkedClip?.copy(
            id = UUID.randomUUID().toString(),
            name = "${linkedClip.name} Copy",
            timelineStartMs = linkedClip.timelineStartMs + 250L,
        )
        val newLayer = src.copy(
            id = newLayerId,
            name = "${src.name} Copy",
            linkedClipId = newClip?.id,
            zOrder = (project.layers.maxOfOrNull { it.zOrder } ?: 0) + 1,
        )
        return project.copy(
            layers = project.layers + newLayer,
            clips = if (newClip != null) project.clips + newClip else project.clips,
        ) to newLayerId
    }

    fun moveLayerOrder(project: ProjectModel, layerId: String, moveUp: Boolean): ProjectModel {
        val sorted = project.layers.sortedBy { it.zOrder }.toMutableList()
        val idx = sorted.indexOfFirst { it.id == layerId }
        if (idx < 0) return project
        val targetIdx = if (moveUp) idx + 1 else idx - 1
        if (targetIdx !in sorted.indices) return project
        val item = sorted.removeAt(idx)
        sorted.add(targetIdx, item)
        return project.copy(layers = sorted.mapIndexed { i, l -> l.copy(zOrder = i) })
    }

    fun groupSelectedLayers(project: ProjectModel, layerIds: Set<String>, groupName: String = "Layer Group"): ProjectModel {
        if (layerIds.isEmpty()) return project
        val groupId = UUID.randomUUID().toString()
        val maxZ = project.layers.filter { it.id in layerIds }.maxOfOrNull { it.zOrder } ?: 0
        val group = LayerModel(
            id = groupId,
            name = groupName,
            kind = LayerKind.GROUP,
            zOrder = maxZ + 1,
        )
        val updated = project.layers.map {
            if (it.id in layerIds && it.kind != LayerKind.GROUP) it.copy(parentGroupId = groupId) else it
        } + group
        return project.copy(layers = updated.sortedBy { it.zOrder }.mapIndexed { i, l -> l.copy(zOrder = i) })
    }

    fun assignToGroup(project: ProjectModel, layerId: String, groupId: String?): ProjectModel {
        return project.copy(
            layers = project.layers.map {
                if (it.id == layerId && it.id != groupId) it.copy(parentGroupId = groupId) else it
            }
        )
    }

    fun toggleVisibility(project: ProjectModel, layerId: String): ProjectModel {
        val target = project.layers.firstOrNull { it.id == layerId } ?: return project
        val nextVisible = !target.visible
        return project.copy(
            layers = project.layers.map { if (it.id == layerId) it.copy(visible = nextVisible) else it },
            clips = project.clips.map { if (target.linkedClipId == it.id) it.copy(visible = nextVisible) else it },
        )
    }

    fun toggleLock(project: ProjectModel, layerId: String): ProjectModel {
        val target = project.layers.firstOrNull { it.id == layerId } ?: return project
        val nextLocked = !target.locked
        return project.copy(
            layers = project.layers.map { if (it.id == layerId) it.copy(locked = nextLocked) else it },
            clips = project.clips.map { if (target.linkedClipId == it.id) it.copy(locked = nextLocked) else it },
        )
    }

    fun updateTransform(
        project: ProjectModel,
        layerId: String,
        updater: (TransformState) -> TransformState,
    ): ProjectModel {
        val target = project.layers.firstOrNull { it.id == layerId } ?: return project
        if (target.locked) return project
        val newTransform = updater(target.transform)
        return project.copy(
            layers = project.layers.map { if (it.id == layerId) it.copy(transform = newTransform) else it },
            clips = project.clips.map { if (target.linkedClipId == it.id) it.copy(transform = newTransform) else it },
        )
    }

    fun addEffectToClip(project: ProjectModel, clipId: String, effectType: EffectType): ProjectModel {
        val effect = EffectNode(type = effectType, enabled = true, intensity = effectType.defaultValue.let {
            if (it == 0f && effectType.maxValue > 0f && effectType != EffectType.BRIGHTNESS && effectType != EffectType.EXPOSURE) {
                (effectType.maxValue * 0.45f).coerceIn(effectType.minValue, effectType.maxValue)
            } else {
                it
            }
        })
        return project.copy(
            clips = project.clips.map { if (it.id == clipId) it.copy(effects = it.effects + effect) else it },
            layers = project.layers.map { if (it.linkedClipId == clipId) it.copy(effects = it.effects + effect) else it },
        )
    }

    fun updateEffectOnClip(
        project: ProjectModel,
        clipId: String,
        effectId: String,
        enabled: Boolean? = null,
        intensity: Float? = null,
    ): ProjectModel {
        fun transformList(list: List<EffectNode>): List<EffectNode> = list.map { node ->
            if (node.id == effectId) {
                node.copy(
                    enabled = enabled ?: node.enabled,
                    intensity = (intensity ?: node.intensity).coerceIn(node.type.minValue, node.type.maxValue),
                )
            } else node
        }
        return project.copy(
            clips = project.clips.map { if (it.id == clipId) it.copy(effects = transformList(it.effects)) else it },
            layers = project.layers.map { if (it.linkedClipId == clipId) it.copy(effects = transformList(it.effects)) else it },
        )
    }

    fun removeEffectFromClip(project: ProjectModel, clipId: String, effectId: String): ProjectModel {
        return project.copy(
            clips = project.clips.map { if (it.id == clipId) it.copy(effects = it.effects.filterNot { e -> e.id == effectId }) else it },
            layers = project.layers.map { if (it.linkedClipId == clipId) it.copy(effects = it.effects.filterNot { e -> e.id == effectId }) else it },
        )
    }

    fun isLayerEffectivelyVisible(project: ProjectModel, layer: LayerModel): Boolean {
        if (!layer.visible) return false
        val parent = layer.parentGroupId?.let { gid -> project.layers.firstOrNull { it.id == gid } }
        return parent?.visible ?: true
    }
}
