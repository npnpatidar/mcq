package com.mcqapp.ui.settings.whatsnew

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import kotlinx.coroutines.delay

/** The Pick button that opens the device gallery (the real picker is not shown). */
private const val TARGET_PICK = "pick-image"

/**
 * The image-pick flow in the editor, played as a scene a script loops through.
 *
 * Adding a picture to a question uses the in-app Pick button next to the image
 * field; picking from the device gallery fills the field and shows a preview.
 * The real system gallery picker is device-dependent, so this scene shows only
 * the in-app part: the finger taps Pick and the resulting image preview appears.
 *
 * The Pick button and the image-URL field label use the same strings the real
 * editor uses ([R.string.pick], [R.string.image_url]) drawn with the app's
 * theme tokens, so it reads in light and dark, at every text size and in both
 * languages. The stage it sits in clears the semantics and carries the written
 * description instead, because an animation cannot be read.
 */
@Composable
internal fun ImagePickDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var picked by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the image was picked and the preview is visible.
            picked = true
            finger.hide()
        },
        script = {
            picked = false
            finger.hide()
            delay(700)
            // 1. The image field is empty; the finger moves to Pick.
            finger.show(targets.center(TARGET_PICK) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_PICK))
            finger.tap()
            // 2. An image is chosen (gallery not shown) and its preview appears.
            picked = true
            delay(1800)
            // Final frame holds the preview.
            finger.hide()
            delay(600)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Card(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = stringResource(R.string.image),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = if (picked) stringResource(R.string.demo_image_pick_sample_name) else "",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.image_url)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = {},
                        modifier = Modifier.demoTarget(targets, TARGET_PICK)
                    ) {
                        Text(stringResource(R.string.pick))
                    }
                }

                if (picked) {
                    Spacer(Modifier.height(12.dp))
                    // A placeholder preview frame: the real image comes from the
                    // device gallery, which is not shown in this demo.
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .background(MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.demo_image_pick_preview_label),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        finger.Draw()
    }
}
