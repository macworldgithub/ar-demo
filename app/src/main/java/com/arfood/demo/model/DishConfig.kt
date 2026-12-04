package com.arfood.demo.model

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import org.json.JSONArray
import org.json.JSONObject

/** Real-world dish size preset in centimeters and meters for 1:1 AR sizing. */
@Immutable
data class DishPortion(
    val id: String,
    val label: String,
    val diameterCm: Int
) {
    val diameterMeters: Float
        get() = diameterCm / 100f
}

/**
 * Data-driven restaurant dish entry loaded from `assets/dishes.json`.
 * Adding a new dish only requires dropping its GLB in `assets/models/` and adding a JSON object.
 */
@Immutable
data class DishConfig(
    val id: String,
    val name: String,
    val subtitle: String,
    val description: String,
    val priceLabel: String,
    val caloriesLabel: String,
    val modelAssetPath: String,
    val defaultDiameterCm: Int,
    val defaultRotationYDeg: Float,
    val ceramicMaterialKeyword: String?,
    val supportsPlateColor: Boolean,
    val portions: List<DishPortion>
) {
    fun defaultPortion(): DishPortion {
        return portions.firstOrNull { it.diameterCm == defaultDiameterCm }
            ?: portions.firstOrNull()
            ?: DishPortion(id = "regular", label = "Regular", diameterCm = defaultDiameterCm)
    }
}

/**
 * Physically based dielectric ceramic plate color & glaze presets.
 * All ceramic glazes are non-metallic (metallic = 0.0) with realistic glaze roughness.
 */
enum class PlateColor(
    val label: String,
    val color: Color,
    val metallic: Float,
    val roughness: Float
) {
    CLASSIC("Classic", Color(0xFFE6E4DF), metallic = 0.0f, roughness = 0.12f),
    PORCELAIN("White", Color(0xFFF5F5F2), metallic = 0.0f, roughness = 0.14f),
    OBSIDIAN("Black", Color(0xFF23262B), metallic = 0.0f, roughness = 0.42f),
    TERRACOTTA("Terracotta", Color(0xFFC4573B), metallic = 0.0f, roughness = 0.38f),
    COBALT("Cobalt", Color(0xFF2A528A), metallic = 0.0f, roughness = 0.15f),
    MATCHA("Matcha", Color(0xFF6D8B68), metallic = 0.0f, roughness = 0.30f),
    OCHRE("Gold", Color(0xFFD6A23E), metallic = 0.0f, roughness = 0.24f)
}

/** Loads restaurant dish configurations from `assets/dishes.json`. */
object DishRepository {
    private const val DISHES_ASSET_FILE = "dishes.json"

    fun loadDishes(context: Context): List<DishConfig> {
        return runCatching {
            val rawJson = context.assets.open(DISHES_ASSET_FILE)
                .bufferedReader()
                .use { it.readText() }
            parseDishes(rawJson)
        }.getOrElse {
            listOf(defaultFallbackDish())
        }.ifEmpty {
            listOf(defaultFallbackDish())
        }
    }

    private fun parseDishes(rawJson: String): List<DishConfig> {
        val array = JSONArray(rawJson)
        return buildList(array.length()) {
            for (i in 0 until array.length()) {
                add(parseDish(array.getJSONObject(i)))
            }
        }
    }

    private fun parseDish(obj: JSONObject): DishConfig {
        val defaultCm = obj.optInt("defaultDiameterCm", 26).coerceIn(8, 80)
        val portionsArray = obj.optJSONArray("portions")
        val portions = if (portionsArray != null && portionsArray.length() > 0) {
            buildList(portionsArray.length()) {
                for (i in 0 until portionsArray.length()) {
                    val p = portionsArray.getJSONObject(i)
                    val cm = p.optInt("diameterCm", defaultCm).coerceIn(8, 80)
                    add(
                        DishPortion(
                            id = p.optString("id", "portion_$i"),
                            label = p.optString("label", "$cm cm"),
                            diameterCm = cm
                        )
                    )
                }
            }
        } else {
            listOf(DishPortion(id = "regular", label = "Regular", diameterCm = defaultCm))
        }

        val keywordRaw = obj.optString("ceramicMaterialKeyword", "").trim()
        return DishConfig(
            id = obj.getString("id"),
            name = obj.getString("name"),
            subtitle = obj.optString("subtitle", ""),
            description = obj.optString("description", ""),
            priceLabel = obj.optString("priceLabel", ""),
            caloriesLabel = obj.optString("caloriesLabel", ""),
            modelAssetPath = obj.getString("modelAssetPath"),
            defaultDiameterCm = defaultCm,
            defaultRotationYDeg = obj.optDouble("defaultRotationYDeg", 0.0).toFloat(),
            ceramicMaterialKeyword = keywordRaw.takeIf { it.isNotEmpty() },
            supportsPlateColor = obj.optBoolean("supportsPlateColor", keywordRaw.isNotEmpty()),
            portions = portions
        )
    }

    private fun defaultFallbackDish(): DishConfig {
        return DishConfig(
            id = "yakisoba-noodles",
            name = "Yakisoba Fried Noodles",
            subtitle = "Wok-seared wheat noodles, crisp cabbage & tare glaze",
            description = "Classic Japanese street-style stir-fried yakisoba noodles.",
            priceLabel = "$14.50",
            caloriesLabel = "620 kcal",
            modelAssetPath = "models/dish.glb",
            defaultDiameterCm = 26,
            defaultRotationYDeg = 0f,
            ceramicMaterialKeyword = "Ceramic",
            supportsPlateColor = true,
            portions = listOf(
                DishPortion("small", "Small", 20),
                DishPortion("regular", "Regular", 26),
                DishPortion("large", "Large", 32)
            )
        )
    }
}

