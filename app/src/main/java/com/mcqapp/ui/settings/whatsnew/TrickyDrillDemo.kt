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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import kotlinx.coroutines.delay

/** The Next button the script taps to finish the one-pass drill. */
private const val TARGET_NEXT = "next"

/**
 * The tricky-cards drill (leeches only) of Study, played as a small scene.
 *
 * A leeches-only drill shows only the tricky cards for one pass, then a
 * summary. The scene shows that pass: a "Tricky" label marks the drill, a card
 * is shown with the "Now flagged as tricky" notice, then the pass ends on the
 * session summary with the one-pass note. The copy and labels come from the
 * real Study strings.
 *
 * Drawn from the app's own composables and theme tokens so it reads in light and
 * dark, at every text size and in both languages. The stage that hosts it
 * carries the written description instead, because an animation cannot be read.
 */
@Composable
internal fun TrickyDrillDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var showSummary by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            showSummary = true
            finger.hide()
        },
        script = {
            // One pass through the drill, reset at the top so a restart is
            // identical to the first run.
            showSummary = false
            finger.hide()
            delay(900)
            // The learner moves on from the tricky card; the drill's one pass
            // ends and the summary appears.
            finger.show(targets.center(TARGET_NEXT) + Offset(0f, 120f))
            finger.moveTo(targets.center(TARGET_NEXT))
            finger.tap()
            showSummary = true
            delay(3200)
            finger.hide()
            delay(600)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        if (showSummary) {
            TrickyDrillSummary(Modifier.fillMaxSize())
        } else {
            TrickyDrillCard(Modifier.fillMaxSize(), targets)
        }
        finger.Draw()
    }
}

/** The drill pass: a tricky label, a question card, and the "flagged as tricky" notice. */
@Composable
private fun TrickyDrillCard(modifier: Modifier, targets: DemoTargets) {
    Column(
        modifier = modifier
            .padding(12.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // The drill is labelled as tricky so it is clear this is not the
        // ordinary due queue.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer,
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.test_setup_type_tricky),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            Text(
                text = pluralStringResource(R.plurals.counts_tricky, 1, 1),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.tertiary,
                maxLines = 1
            )
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = stringResource(R.string.demo_tricky_drill_card_question),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        // The notice the real Study screen shows when a card is flagged tricky.
        Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.Warning,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onErrorContainer
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.study_polish_leech_notice),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }

        Spacer(Modifier.height(4.dp))

        // A Next button, like the real study footer, to end this one pass.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .demoTarget(targets, TARGET_NEXT)
                .background(
                    MaterialTheme.colorScheme.primary,
                    RoundedCornerShape(20.dp)
                )
                .padding(vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.next),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimary,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

/** The end of the one-pass drill: a short summary with the one-pass note. */
@Composable
private fun TrickyDrillSummary(modifier: Modifier) {
    Column(
        modifier = modifier
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(R.string.session_complete),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = stringResource(R.string.study_session_summary, 1, 0, 1),
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            text = stringResource(R.string.study_polish_drill_one_pass),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
