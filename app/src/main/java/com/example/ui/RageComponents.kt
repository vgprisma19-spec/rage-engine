package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.Vec3
import com.example.ui.theme.DmMonoFontFamily
import com.example.ui.theme.ManropeFontFamily
import com.example.ui.theme.RageColors

@Composable
fun RageSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 16.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = RageColors.TextMuted
        )
        trailing?.invoke()
    }
}

@Composable
fun RageWideButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    danger: Boolean = false
) {
    val bg = when {
        danger -> RageColors.DangerBg
        primary -> Color(0xFF2D4434)
        else -> RageColors.SurfaceElevated
    }
    val border = when {
        danger -> RageColors.DangerBorder
        primary -> Color(0xFF54724D)
        else -> Color(0xFF304047)
    }
    val fg = when {
        danger -> Color(0xFFE4A194)
        primary -> Color(0xFFD5F2C0)
        else -> Color(0xFFAABBB7)
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(6.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .padding(vertical = 3.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
            Text(
                text = text,
                color = fg,
                fontFamily = ManropeFontFamily,
                fontSize = 12.sp,
                fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun RageSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(RageColors.InputBg)
            .border(1.dp, Color(0xFF2B363F), RoundedCornerShape(6.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(Icons.Default.Search, contentDescription = null, tint = Color(0xFF71808B), modifier = Modifier.size(16.dp))
        Box(modifier = Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(placeholder, color = Color(0xFF71808B), fontSize = 12.sp)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(color = Color(0xFFDBE4E7), fontFamily = ManropeFontFamily, fontSize = 12.sp),
                cursorBrush = SolidColor(RageColors.AccentLime),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun <T> RageDropdownField(
    label: String,
    selectedLabel: String,
    options: List<Pair<T, String>>,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Text(
            text = label,
            color = Color(0xFFAEBDB9),
            fontSize = 11.sp,
            fontFamily = ManropeFontFamily,
            modifier = Modifier.padding(bottom = 5.dp)
        )
        Box {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 44.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFF11191E))
                    .border(1.dp, Color(0xFF344149), RoundedCornerShape(6.dp))
                    .clickable { expanded = true }
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = selectedLabel,
                    color = Color(0xFFDCE6E3),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = RageColors.TextSecondary)
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.background(RageColors.SurfaceModal)
            ) {
                options.forEach { (value, optionLabel) ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = optionLabel,
                                color = RageColors.TextPrimary,
                                fontSize = 12.sp
                            )
                        },
                        onClick = {
                            expanded = false
                            onSelect(value)
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun RageSliderField(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(
            text = label,
            color = Color(0xFFAEBDB9),
            fontSize = 11.sp,
            fontFamily = ManropeFontFamily
        )
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = RageColors.AccentLime,
                activeTrackColor = RageColors.AccentLime,
                inactiveTrackColor = Color(0xFF2B363F)
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun RageCheckField(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = null,
            colors = CheckboxDefaults.colors(
                checkedColor = RageColors.AccentLime,
                checkmarkColor = Color(0xFF111A13),
                uncheckedColor = RageColors.TextSecondary
            )
        )
        Text(
            text = label,
            color = Color(0xFFAEBDB9),
            fontSize = 12.sp,
            fontFamily = ManropeFontFamily
        )
    }
}

@Composable
fun RageVectorRow(
    title: String,
    vector: Vec3,
    onVectorChange: (Vec3) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFF819099),
            modifier = Modifier.padding(bottom = 8.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AxisInputBox(
                axis = "X",
                value = vector.x,
                onCommit = { onVectorChange(vector.copy(x = it)) },
                modifier = Modifier.weight(1f).testTag("${title.lowercase()}_x_input")
            )
            AxisInputBox(
                axis = "Y",
                value = vector.y,
                onCommit = { onVectorChange(vector.copy(y = it)) },
                modifier = Modifier.weight(1f).testTag("${title.lowercase()}_y_input")
            )
            AxisInputBox(
                axis = "Z",
                value = vector.z,
                onCommit = { onVectorChange(vector.copy(z = it)) },
                modifier = Modifier.weight(1f).testTag("${title.lowercase()}_z_input")
            )
        }
    }
}

@Composable
private fun AxisInputBox(
    axis: String,
    value: Float,
    onCommit: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val formatted = remember(value) { String.format(java.util.Locale.US, "%.2f", value) }
    var text by remember(formatted) { mutableStateOf(formatted) }

    Row(
        modifier = modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(RageColors.InputBg)
            .border(1.dp, Color(0xFF2E3A42), RoundedCornerShape(5.dp))
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = axis,
            fontFamily = DmMonoFontFamily,
            fontSize = 10.sp,
            color = Color(0xFF8DA19A)
        )
        BasicTextField(
            value = text,
            onValueChange = { next ->
                text = next
                next.toFloatOrNull()?.takeIf { it.isFinite() }?.let(onCommit)
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            textStyle = TextStyle(color = Color(0xFFD5E0DF), fontFamily = DmMonoFontFamily, fontSize = 11.sp),
            cursorBrush = SolidColor(RageColors.AccentLime),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun RageHelperCopy(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = Color(0xFF87999D),
        fontSize = 11.sp,
        lineHeight = 16.sp,
        modifier = modifier.padding(vertical = 4.dp)
    )
}
