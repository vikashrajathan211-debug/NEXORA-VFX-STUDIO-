package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.NodeGraph
import com.example.core.NodeModel
import com.example.core.NodeType
import com.example.core.SocketDataType
import com.example.engine.NodeGraphEngine
import com.example.ui.theme.MonoTextStyles
import com.example.ui.theme.StudioTheme
import kotlin.math.roundToInt

private const val NODE_WIDTH_DP = 132f
private const val NODE_HEADER_DP = 20f
private const val SOCKET_ROW_DP = 18f

@Composable
fun NodeEditorPanel(
    graph: NodeGraph,
    selectedNodeId: String?,
    canNodeUndo: Boolean,
    canNodeRedo: Boolean,
    onSelectNode: (String?) -> Unit,
    onAddNode: (NodeType) -> Unit,
    onDeleteNode: (String) -> Unit,
    onMoveNode: (String, Float, Float) -> Unit,
    onToggleBypass: (String) -> Unit,
    onConnectSockets: (String, String, String, String) -> Unit,
    onDisconnectWire: (String) -> Unit,
    onPanZoomChange: (Float, Float, Float) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onRenderComposite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = StudioTheme.colors
    val density = LocalDensity.current.density
    val validation = remember(graph) { NodeGraphEngine.validateGraph(graph) }
    var addMenuOpen by remember { mutableStateOf(false) }
    var pendingFromSocket by remember { mutableStateOf<Triple<String, String, SocketDataType>?>(null) }

    val zoom = graph.zoom.coerceIn(0.55f, 1.8f)

    Column(modifier = modifier.fillMaxSize().background(c.void).border(0.5.dp, c.border)) {
        // Node Editor Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .background(c.elevated)
                .border(0.5.dp, c.border)
                .padding(horizontal = 6.dp)
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Box {
                StudioToolButton(
                    icon = Icons.Default.Add,
                    contentDescription = "Add node",
                    label = "Node",
                    active = true,
                    onClick = { addMenuOpen = true },
                    visualHeight = 20.dp,
                    testTag = "node_add_btn",
                )
                DropdownMenu(
                    expanded = addMenuOpen,
                    onDismissRequest = { addMenuOpen = false },
                    modifier = Modifier.background(c.elevated).border(0.75.dp, c.bevel),
                ) {
                    NodeType.entries.filter { it != NodeType.OUTPUT }.forEach { nt ->
                        DropdownMenuItem(
                            text = {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Box(Modifier.size(8.dp).background(Color(nt.colorHex), CircleShape))
                                    Text("${nt.label} (${nt.category})", color = c.textPrimary, fontSize = 11.sp)
                                }
                            },
                            onClick = {
                                addMenuOpen = false
                                onAddNode(nt)
                            },
                            modifier = Modifier.height(30.dp),
                        )
                    }
                }
            }
            StudioIconButton(Icons.AutoMirrored.Filled.Undo, "Node undo", onUndo, enabled = canNodeUndo)
            StudioIconButton(Icons.AutoMirrored.Filled.Redo, "Node redo", onRedo, enabled = canNodeRedo)
            StudioToolButton(
                icon = Icons.Default.Delete,
                contentDescription = "Delete selected node",
                enabled = selectedNodeId != null,
                accentColor = c.danger,
                onClick = { selectedNodeId?.let(onDeleteNode) },
                visualHeight = 20.dp,
            )
            StudioToolButton(
                icon = Icons.Default.LinkOff,
                contentDescription = "Clear wire selection",
                enabled = pendingFromSocket != null,
                onClick = { pendingFromSocket = null },
                visualHeight = 20.dp,
            )
            StudioIconButton(Icons.Default.ZoomOut, "Zoom out graph", { onPanZoomChange(graph.panX, graph.panY, (zoom - 0.15f).coerceIn(0.55f, 1.8f)) })
            Text("${(zoom * 100).roundToInt()}%", color = c.textMuted, style = MonoTextStyles.micro)
            StudioIconButton(Icons.Default.ZoomIn, "Zoom in graph", { onPanZoomChange(graph.panX, graph.panY, (zoom + 0.15f).coerceIn(0.55f, 1.8f)) })
            StudioToolButton(
                icon = Icons.Default.PlayArrow,
                contentDescription = "Evaluate node graph",
                label = "Eval",
                active = true,
                accentColor = c.live,
                onClick = onRenderComposite,
                visualHeight = 20.dp,
                testTag = "node_eval_btn",
            )
            Spacer(Modifier.width(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                val validColor = if (validation.valid) c.live else c.danger
                androidx.compose.material3.Icon(
                    imageVector = if (validation.valid) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                    contentDescription = null,
                    tint = validColor,
                    modifier = Modifier.size(12.dp),
                )
                Text(
                    text = if (validation.valid) "${graph.nodes.size}N/${graph.connections.size}W OK" else validation.errors.firstOrNull().orEmpty(),
                    color = validColor,
                    style = MonoTextStyles.micro,
                    maxLines = 1,
                )
            }
            if (pendingFromSocket != null) {
                StudioTextBadge("WIRE: TAP INPUT", c.audio)
            }
        }

        // Interactive Graph Canvas
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(c.void)
                .pointerInput(graph.panX, graph.panY, zoom) {
                    detectTransformGestures { _, pan, gestureZoom, _ ->
                        val nextZoom = (zoom * gestureZoom).coerceIn(0.55f, 1.8f)
                        onPanZoomChange(graph.panX + pan.x, graph.panY + pan.y, nextZoom)
                    }
                }
                .clickable(interactionSource = null, indication = null) {
                    onSelectNode(null)
                    pendingFromSocket = null
                }
        ) {
            val gridColor = c.border.copy(alpha = 0.25f)
            val nodeMap = remember(graph.nodes) { graph.nodes.associateBy { it.id } }

            // Background Grid + Bezier Wires
            Canvas(modifier = Modifier.fillMaxSize()) {
                val step = 28f * density * zoom
                var gx = ((graph.panX % step) + step) % step
                while (gx < size.width) {
                    drawLine(gridColor, Offset(gx, 0f), Offset(gx, size.height), 0.75f)
                    gx += step
                }
                var gy = ((graph.panY % step) + step) % step
                while (gy < size.height) {
                    drawLine(gridColor, Offset(0f, gy), Offset(size.width, gy), 0.75f)
                    gy += step
                }

                // Draw node connection wires
                for (conn in graph.connections) {
                    val from = nodeMap[conn.fromNodeId] ?: continue
                    val to = nodeMap[conn.toNodeId] ?: continue
                    val outIdx = from.type.outputs.indexOfFirst { it.first == conn.fromSocket }.coerceAtLeast(0)
                    val inIdx = to.type.inputs.indexOfFirst { it.first == conn.toSocket }.coerceAtLeast(0)
                    val dataType = from.type.outputs.getOrNull(outIdx)?.second ?: SocketDataType.RGBA

                    val startX = graph.panX + (from.posX + NODE_WIDTH_DP) * density * zoom
                    val startY = graph.panY + (from.posY + NODE_HEADER_DP + 10f + outIdx * SOCKET_ROW_DP) * density * zoom
                    val endX = graph.panX + to.posX * density * zoom
                    val endY = graph.panY + (to.posY + NODE_HEADER_DP + 10f + inIdx * SOCKET_ROW_DP) * density * zoom

                    val cpOffset = ((endX - startX).coerceAtLeast(50f * zoom)) * 0.5f
                    val wireColor = if (dataType == SocketDataType.MASK) Color(0xFFFB7185) else Color(0xFF00C8F0)
                    val path = Path().apply {
                        moveTo(startX, startY)
                        cubicTo(startX + cpOffset, startY, endX - cpOffset, endY, endX, endY)
                    }
                    drawPath(path, wireColor.copy(alpha = 0.85f), style = Stroke(width = 2.5f * zoom))
                }
            }

            // Draggable Node Cards
            for (node in graph.nodes) {
                val selected = node.id == selectedNodeId
                val screenX = (graph.panX + node.posX * density * zoom).roundToInt()
                val screenY = (graph.panY + node.posY * density * zoom).roundToInt()
                var dragX by remember(node.id, node.posX) { mutableFloatStateOf(node.posX) }
                var dragY by remember(node.id, node.posY) { mutableFloatStateOf(node.posY) }
                val accent = Color(node.type.colorHex)

                Column(
                    modifier = Modifier
                        .offset { IntOffset(screenX, screenY) }
                        .width((NODE_WIDTH_DP * zoom).dp)
                        .testTag("node_card_${node.id}")
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (node.bypassed) c.base else c.panel)
                        .border(
                            width = if (selected) 1.5.dp else 0.75.dp,
                            color = if (selected) c.playhead else accent.copy(alpha = 0.75f),
                            shape = RoundedCornerShape(3.dp),
                        )
                        .clickable { onSelectNode(node.id) }
                        .pointerInput(node.id, zoom, density) {
                            detectDragGestures(
                                onDragStart = {
                                    dragX = node.posX
                                    dragY = node.posY
                                    onSelectNode(node.id)
                                },
                                onDrag = { change, drag ->
                                    change.consume()
                                    dragX += drag.x / (density * zoom)
                                    dragY += drag.y / (density * zoom)
                                    onMoveNode(node.id, dragX, dragY)
                                },
                            )
                        }
                ) {
                    // Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height((NODE_HEADER_DP * zoom).dp)
                            .background(accent.copy(alpha = 0.25f))
                            .padding(horizontal = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = node.title,
                            color = if (node.bypassed) c.textMuted else c.textPrimary,
                            fontSize = (9f * zoom).coerceIn(7f, 12f).sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        androidx.compose.material3.Icon(
                            imageVector = if (node.bypassed) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = "Bypass node",
                            tint = if (node.bypassed) c.textMuted else accent,
                            modifier = Modifier.size((11f * zoom).dp).clickable { onToggleBypass(node.id) },
                        )
                    }

                    // Sockets body
                    val maxRows = maxOf(node.type.inputs.size, node.type.outputs.size, 1)
                    Column(modifier = Modifier.padding(vertical = 3.dp, horizontal = 3.dp)) {
                        for (row in 0 until maxRows) {
                            Row(
                                modifier = Modifier.fillMaxWidth().height((SOCKET_ROW_DP * zoom).dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                // Input socket
                                val inSock = node.type.inputs.getOrNull(row)
                                if (inSock != null) {
                                    val sockColor = if (inSock.second == SocketDataType.MASK) Color(0xFFFB7185) else Color(0xFF00C8F0)
                                    val incomingConn = graph.connections.firstOrNull { it.toNodeId == node.id && it.toSocket == inSock.first }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .clickable {
                                                val pending = pendingFromSocket
                                                if (pending != null) {
                                                    onConnectSockets(pending.first, pending.second, node.id, inSock.first)
                                                    pendingFromSocket = null
                                                } else if (incomingConn != null) {
                                                    onDisconnectWire(incomingConn.id)
                                                }
                                            }
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size((9f * zoom).dp)
                                                .clip(CircleShape)
                                                .background(if (incomingConn != null) sockColor else c.void)
                                                .border(1.2.dp, sockColor, CircleShape)
                                        )
                                        Spacer(Modifier.width(3.dp))
                                        Text(inSock.first, color = c.textSecondary, style = MonoTextStyles.micro.copy(fontSize = (8f * zoom).coerceIn(6f, 10f).sp))
                                    }
                                } else {
                                    Spacer(Modifier.width(4.dp))
                                }

                                // Output socket
                                val outSock = node.type.outputs.getOrNull(row)
                                if (outSock != null) {
                                    val sockColor = if (outSock.second == SocketDataType.MASK) Color(0xFFFB7185) else Color(0xFF00C8F0)
                                    val isPending = pendingFromSocket?.first == node.id && pendingFromSocket?.second == outSock.first
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.clickable {
                                            pendingFromSocket = if (isPending) null else Triple(node.id, outSock.first, outSock.second)
                                        }
                                    ) {
                                        Text(outSock.first, color = if (isPending) c.audio else c.textSecondary, style = MonoTextStyles.micro.copy(fontSize = (8f * zoom).coerceIn(6f, 10f).sp))
                                        Spacer(Modifier.width(3.dp))
                                        Box(
                                            modifier = Modifier
                                                .size((9f * zoom).dp)
                                                .clip(CircleShape)
                                                .background(if (isPending) c.audio else sockColor)
                                                .border(1.2.dp, Color.White.copy(alpha = 0.7f), CircleShape)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
