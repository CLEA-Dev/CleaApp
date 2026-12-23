package com.drcmind.cleaapp.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

val Shapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),      // Champs et chips (spec §3)
    medium = RoundedCornerShape(12.dp),    // Cartes standard et bandeaux (spec §3)
    large = RoundedCornerShape(16.dp),     // Cartes héros / coach / cycle (spec §3)
    extraLarge = RoundedCornerShape(28.dp) // Dialogues et ModalBottomSheet (spec §3)
)
