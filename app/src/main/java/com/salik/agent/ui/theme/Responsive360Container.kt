package com.salik.agent.ui.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Ensures compact viewports (<= 360dp) keep comfortable padding without horizontal overflow.
 */
@Composable
fun Responsive360Container(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val horizontalPadding = if (maxWidth < 360.dp) 8.dp else 16.dp
        Box(modifier = Modifier.padding(horizontal = horizontalPadding)) {
            content()
        }
    }
}
