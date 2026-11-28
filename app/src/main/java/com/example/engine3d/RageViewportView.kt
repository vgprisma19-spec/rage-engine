package com.example.engine3d

import android.annotation.SuppressLint
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.example.model.ProjectAsset
import com.example.model.RenderSettings
import com.example.model.SceneObject
import com.example.model.TransformTool
import com.example.model.Vec3
import kotlinx.coroutines.delay
import kotlin.math.hypot

@SuppressLint("ClickableViewAccessibility")
@Composable
fun RageViewportView(
    objects: List<SceneObject>,
    assets: List<ProjectAsset>,
    selectedId: String?,
    tool: TransformTool,
    showGrid: Boolean,
    renderSettings: RenderSettings,
    playing: Boolean,
    onSelect: (String?) -> Unit,
    onTransform: (String, TransformSnapshot) -> Unit,
    onRendererError: (String?) -> Unit,
    onListenerPose: (Vec3, Vec3) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentOnTransform by rememberUpdatedState(onTransform)
    val currentOnError by rememberUpdatedState(onRendererError)
    val currentOnPose by rememberUpdatedState(onListenerPose)

    val renderer = remember {
        RageGlRenderer(
            context = context,
            onSelectObject = { id -> currentOnSelect(id) },
            onTransformObject = { id, snap -> currentOnTransform(id, snap) },
            onRendererError = { msg -> currentOnError(msg) }
        )
    }

    LaunchedEffect(objects, assets, selectedId, tool, showGrid, renderSettings, playing) {
        renderer.objects = objects
        renderer.assets = assets
        renderer.selectedId = selectedId
        renderer.tool = tool
        renderer.showGrid = showGrid
        renderer.renderSettings = renderSettings
        renderer.playing = playing
    }

    LaunchedEffect(renderer) {
        while (true) {
            currentOnPose(renderer.liveListenerPos, renderer.liveListenerForward)
            delay(250L)
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            object : GLSurfaceView(ctx) {
                private var lastX = 0f
                private var lastY = 0f
                private var downX = 0f
                private var downY = 0f
                private var moved = false
                private var draggingGizmo = false
                private var multiTouchActive = false

                private val scaleDetector = ScaleGestureDetector(
                    ctx,
                    object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                        override fun onScale(detector: ScaleGestureDetector): Boolean {
                            val factor = detector.scaleFactor
                            queueEvent { renderer.onPinchZoom(factor) }
                            return true
                        }
                    }
                )

                init {
                    setEGLContextClientVersion(3)
                    setEGLConfigChooser(8, 8, 8, 8, 24, 0)
                    setRenderer(renderer)
                    renderMode = RENDERMODE_CONTINUOUSLY
                }

                override fun onTouchEvent(event: MotionEvent): Boolean {
                    scaleDetector.onTouchEvent(event)
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            downX = event.x
                            downY = event.y
                            lastX = event.x
                            lastY = event.y
                            moved = false
                            multiTouchActive = false
                            val tx = event.x
                            val ty = event.y
                            queueEvent {
                                draggingGizmo = renderer.tryBeginGizmoDrag(tx, ty)
                            }
                        }
                        MotionEvent.ACTION_POINTER_DOWN -> {
                            multiTouchActive = true
                            draggingGizmo = false
                            lastX = (event.getX(0) + event.getX(1)) * 0.5f
                            lastY = (event.getY(0) + event.getY(1)) * 0.5f
                        }
                        MotionEvent.ACTION_MOVE -> {
                            if (event.pointerCount >= 2) {
                                val cx = (event.getX(0) + event.getX(1)) * 0.5f
                                val cy = (event.getY(0) + event.getY(1)) * 0.5f
                                val dx = cx - lastX
                                val dy = cy - lastY
                                lastX = cx
                                lastY = cy
                                moved = true
                                queueEvent { renderer.onPanDrag(dx, dy) }
                            } else if (!multiTouchActive) {
                                val dx = event.x - lastX
                                val dy = event.y - lastY
                                lastX = event.x
                                lastY = event.y
                                if (hypot(event.x - downX, event.y - downY) > 12f) {
                                    moved = true
                                }
                                val tx = event.x
                                val ty = event.y
                                queueEvent {
                                    if (draggingGizmo) {
                                        renderer.onGizmoDrag(tx, ty)
                                    } else {
                                        renderer.onOrbitDrag(dx, dy)
                                    }
                                }
                            }
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            val wasTap = event.actionMasked == MotionEvent.ACTION_UP && !moved && !multiTouchActive && !draggingGizmo
                            val tx = event.x
                            val ty = event.y
                            queueEvent {
                                if (draggingGizmo) {
                                    renderer.onGizmoEnd()
                                    draggingGizmo = false
                                }
                                if (wasTap) {
                                    renderer.onTap(tx, ty)
                                }
                            }
                        }
                    }
                    return true
                }
            }
        }
    )
}
