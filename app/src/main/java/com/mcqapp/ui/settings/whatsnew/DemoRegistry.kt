package com.mcqapp.ui.settings.whatsnew

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.mcqapp.BuildConfig
import com.mcqapp.R

/**
 * One feature demo card on the What's new page.
 *
 * Each demo lives in its own *Demo.kt file and owns its own per-demo string
 * resources (`strings_demo_<id>.xml` / `strings_demo_<id>_hi.xml`) so new demos
 * can be added in parallel without editing shared chrome or other demos.
 *
 * [id] is a stable slug used for test tags (`whats_new_demo_stage_<id>`).
 * [versionLabel] is the version the feature shipped in (shown next to the
 * "New" badge); use the literal release version string for that feature.
 */
internal data class DemoCardDef(
    val id: String,
    @StringRes val titleRes: Int,
    @StringRes val bodyRes: Int,
    @StringRes val demoDescriptionRes: Int,
    val versionLabel: String,
    val demo: @Composable (active: Boolean, modifier: Modifier) -> Unit,
)

/**
 * All what's-new demo cards, in display order (newest first).
 *
 * To add a demo in parallel: create `XxxDemo.kt` with a `@Composable` scene
 * that uses [DemoLoop]/[DemoTargets]/[DemoFinger], add its strings in new
 * `values/strings_demo_xxx.xml` and `values-hi/strings_demo_xxx_hi.xml` files,
 * then append one [DemoCardDef] entry here. No other existing demo file or
 * per-demo string file needs to change.
 */
internal fun demoCards(): List<DemoCardDef> = listOf(
    DemoCardDef(
        id = "hidden_cards",
        titleRes = R.string.demo_hidden_cards_title,
        bodyRes = R.string.demo_hidden_cards_body,
        demoDescriptionRes = R.string.demo_hidden_cards_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> HiddenCardsDemo(active = active, modifier = modifier) },
    ),
)
