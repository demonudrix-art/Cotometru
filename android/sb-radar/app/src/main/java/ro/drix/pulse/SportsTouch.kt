package ro.drix.pulse

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType

// Keep the familiar RC47 Material touch ripple; add a restrained press response.
// No delays, gesture interception or synthetic clicks: clickable still owns semantics.
internal fun Modifier.sportsTap(enabled:Boolean=true,onClick:()->Unit):Modifier = composed {
    val context=LocalContext.current
    val motion=SportsMotion.enabled(context)
    val haptic=LocalHapticFeedback.current
    val source=remember{MutableInteractionSource()}
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if(motion&&enabled&&pressed)0.965f else 1f,
        animationSpec=spring(dampingRatio=.86f,stiffness=650f),label="Sports touch")
    this.graphicsLayer{scaleX=scale;scaleY=scale}
        .clickable(interactionSource=source,indication=LocalIndication.current,enabled=enabled,onClick={haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove);onClick()})
}
