package com.arfood.demo.ar

import com.google.android.filament.View

/**
 * Enables soft PCF shadows on SceneView's Filament [View] without altering
 * SceneView's default ColorGrading, FXAA, or AR camera exposure pipeline.
 */
fun configureShadowsOnView(view: View) {
    view.setShadowingEnabled(true)
    view.setShadowType(View.ShadowType.PCF)
}
