package com.arfood.demo.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arfood.demo.model.DishConfig
import com.arfood.demo.model.DishPortion
import com.arfood.demo.model.PlateColor

val AccentOrange = Color(0xFFFF7A2F)
val SurfaceDark = Color(0xFF111318)
val CardBg = Color(0xDD14171F)
val ChipBg = Color(0xFF232834)
val MutedText = Color(0xFFB3B9C6)

@Composable
fun StatusBanner(
    modifier: Modifier = Modifier,
    text: String,
    isLoading: Boolean,
    isError: Boolean
) {
    Surface(
        modifier = modifier,
        color = if (isError) Color(0xDD6E1B1B) else CardBg,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = AccentOrange
                )
            }
            Text(
                text = text,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun DishControlPanel(
    modifier: Modifier = Modifier,
    dish: DishConfig,
    selectedPortion: DishPortion,
    selectedPlateColor: PlateColor,
    showActionButtons: Boolean,
    scaleBadgeLabel: String,
    onPortionSelected: (DishPortion) -> Unit,
    onPlateColorSelected: (PlateColor) -> Unit,
    onRotateClick: () -> Unit,
    onResetClick: () -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = CardBg,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = dish.name,
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (dish.priceLabel.isNotBlank()) {
                        Text(
                            text = listOf(dish.priceLabel, dish.caloriesLabel)
                                .filter { it.isNotBlank() }
                                .joinToString(" • "),
                            color = MutedText,
                            fontSize = 12.sp
                        )
                    }
                }
                Surface(
                    color = AccentOrange.copy(alpha = 0.18f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, AccentOrange.copy(alpha = 0.6f))
                ) {
                    Text(
                        text = scaleBadgeLabel,
                        color = AccentOrange,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (dish.portions.size > 1) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    dish.portions.forEach { portion ->
                        val selected = portion == selectedPortion
                        Surface(
                            modifier = Modifier.weight(1f),
                            onClick = { onPortionSelected(portion) },
                            color = if (selected) AccentOrange else ChipBg,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                1.dp,
                                if (selected) AccentOrange else Color.White.copy(alpha = 0.1f)
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = portion.label,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${portion.diameterCm} cm",
                                    color = if (selected) Color.White.copy(alpha = 0.9f) else MutedText,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }

            if (dish.supportsPlateColor) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Plate Glaze",
                        color = MutedText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = selectedPlateColor.label,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PlateColor.entries.forEach { plateColor ->
                        val selected = plateColor == selectedPlateColor
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .border(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) AccentOrange else Color.White.copy(alpha = 0.18f),
                                    shape = CircleShape
                                )
                                .padding(3.dp)
                                .clip(CircleShape)
                                .background(plateColor.color)
                                .border(
                                    width = 1.dp,
                                    color = Color.White.copy(alpha = 0.25f),
                                    shape = CircleShape
                                )
                                .clickable { onPlateColorSelected(plateColor) }
                        )
                    }
                }
            }

            if (showActionButtons) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        modifier = Modifier.weight(1f),
                        onClick = onRotateClick,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(text = "Rotate 45°", color = Color.White, fontSize = 13.sp)
                    }
                    Button(
                        modifier = Modifier.weight(1f),
                        onClick = onResetClick,
                        colors = ButtonDefaults.buttonColors(containerColor = ChipBg),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(text = "Reset", color = Color.White, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

