package com.pixelate.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.pixelate.ui.theme.Hub
import com.pixelate.ui.theme.LocalPalette
import com.pixelate.ui.theme.Type

/** Labelled text field that looks the same on paper and on the night board. */
@Composable
fun HubField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    hint: String? = null,
    password: Boolean = false,
    numeric: Boolean = false,
    singleLine: Boolean = true,
    onDone: (() -> Unit)? = null,
) {
    val p = LocalPalette.current
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Column(modifier) {
        Text(label, style = Type.Label, color = p.muted)
        Spacer(Modifier.height(6.dp))
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = singleLine,
            textStyle = Type.Body.copy(color = p.text),
            cursorBrush = SolidColor(if (p.dark) Hub.Mango else Hub.Ink),
            interactionSource = source,
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = when {
                password -> KeyboardType.Password
                numeric -> KeyboardType.Number
                else -> KeyboardType.Text
            }),
            keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (p.dark) p.raised else Hub.White)
                        .border(if (focused) 2.dp else 1.dp, if (focused) Hub.Mango else p.line, RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                ) {
                    if (value.isEmpty() && placeholder.isNotEmpty()) Text(placeholder, style = Type.Body, color = p.muted.copy(alpha = 0.7f))
                    inner()
                }
            },
        )
        if (hint != null) {
            Spacer(Modifier.height(4.dp))
            Text(hint, style = Type.Small, color = p.muted)
        }
    }
}

/** A row of mutually exclusive choices (payment method, report range). */
@Composable
fun <T> Segmented(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Row(
        modifier.clip(RoundedCornerShape(14.dp)).background(p.raised).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { (value, text) ->
            val on = value == selected
            Box(
                Modifier
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (on) (if (p.dark) Hub.Mango else Hub.Ink) else androidx.compose.ui.graphics.Color.Transparent)
                    .clickable { onSelect(value) }
                    .pointerHoverIcon(PointerIcon.Hand)
                    .padding(horizontal = 16.dp, vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(text, style = Type.Strong, color = if (on) (if (p.dark) Hub.Ink else Hub.White) else p.text)
            }
        }
    }
}

/** On/off switch with its label; used for "available" and "open". */
@Composable
fun Toggle(on: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, label: String? = null) {
    val p = LocalPalette.current
    Row(
        modifier.clickable { onChange(!on) }.pointerHoverIcon(PointerIcon.Hand),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(46.dp, 28.dp).clip(RoundedCornerShape(50))
                .background(if (on) Hub.Calamansi else p.line)
                .padding(3.dp),
            contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
        ) { Box(Modifier.size(22.dp).clip(CircleShape).background(Hub.White)) }
        if (label != null) {
            Spacer(Modifier.width(10.dp))
            Text(label, style = Type.Strong, color = p.text)
        }
    }
}
