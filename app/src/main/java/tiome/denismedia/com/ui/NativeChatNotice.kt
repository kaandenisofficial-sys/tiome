package tiome.denismedia.com.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun NativeChatNotice(messageId: String, text: String, modifier: Modifier = Modifier) {
    Box(Modifier.fillMaxWidth().testTag("message-notice-row-$messageId"), contentAlignment = Alignment.Center) {
        Surface(
            modifier = modifier.widthIn(max = 320.dp).testTag("message-notice-$messageId"),
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFF171717),
        ) {
            Text(
                text,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal),
                color = Color(0xFFB0B0B5),
                textAlign = TextAlign.Center,
            )
        }
    }
}
