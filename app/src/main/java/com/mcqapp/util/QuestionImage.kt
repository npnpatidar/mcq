package com.mcqapp.util

import android.graphics.Bitmap
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.mcqapp.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Whether http(s) images may be fetched. Provided once at the nav root from
 * the stored setting; the default is off so any host that forgets to provide
 * it stays private.
 */
val LocalLoadRemoteImages = compositionLocalOf { false }

/** True when Coil would fetch [src] over the network instead of reading it locally. */
internal fun isRemoteImageSrc(src: String): Boolean =
    src.startsWith("http://", ignoreCase = true) ||
        src.startsWith("https://", ignoreCase = true)

/**
 * Renders a question's image. The default description is null because a
 * decorative image should be silent — but every *content-bearing* call site must
 * pass a localized description. Study's passage, stem, option and answer/picture
 * sites all do; `StudyPolishStructureGuardTest` guards that so a new call cannot
 * quietly drop its spoken description.
 */
@Composable
fun QuestionImage(
    src: String?,
    modifier: Modifier = Modifier,
    contentDescription: String? = null
) {
    if (src == null) return
    if (src.startsWith("data:image")) {
        DataUriPreview(src, modifier, contentDescription)
    } else if (isRemoteImageSrc(src) && !LocalLoadRemoteImages.current) {
        // Privacy default: never hand Coil a network URL while the setting
        // is off. Tell the reader the slot is not empty so a question that
        // says "see the image below" still makes sense.
        Text(
            text = stringResource(R.string.remote_image_hidden_turn_on_load_remote_images_in_settin),
            modifier = modifier
        )
    } else {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(src)
                .crossfade(true)
                .build(),
            contentDescription = contentDescription,
            modifier = modifier
                .fillMaxWidth()
                .testTag("question-image")
                .heightIn(max = 240.dp),
            contentScale = ContentScale.Fit
        )
    }
}

/**
 * An embedded data-URI picture: a cache hit draws on the first frame, so
 * scrolling back to it never decodes again. A miss decodes once off the main
 * thread and draws nothing until the bitmap is ready — the same first frame
 * the learner saw before the cache existed. The drawn image keeps its
 * original sizing (`fillMaxWidth`, `heightIn(max = 240.dp)`, `Fit`), so the
 * final layout is unchanged.
 */
@Composable
private fun DataUriPreview(
    src: String,
    modifier: Modifier,
    contentDescription: String?
) {
    var bitmap by remember(src) { mutableStateOf(ImagePreviewCache.decoded(src)) }
    // Undecodable data shows the old fallback text, as before.
    var failed by remember(src) { mutableStateOf(false) }
    LaunchedEffect(src) {
        if (bitmap != null) return@LaunchedEffect
        val decoded = withContext(Dispatchers.Default) {
            try {
                val bytes = Base64.decode(src.substringAfter("base64,"), Base64.DEFAULT)
                // Subsampled decode: an oversized payload must not be expanded
                // to full size before anything can reject it.
                decodeBounded(bytes, MAX_PREVIEW_DIMENSION)
            } catch (e: Throwable) {
                // Base64 and BitmapFactory both raise OutOfMemoryError on a
                // hostile image, and that is an Error, not an Exception.
                null
            }
        }
        if (decoded == null) {
            failed = true
        } else {
            ImagePreviewCache.put(src, decoded)
            bitmap = decoded
        }
    }
    val ready = bitmap
    if (ready != null) {
        Image(
            bitmap = ready.asImageBitmap(),
            contentDescription = contentDescription,
            modifier = modifier
                .fillMaxWidth()
                .heightIn(max = 240.dp)
                .testTag("question-image"),
            contentScale = ContentScale.Fit
        )
    } else if (failed) {
        Text(stringResource(R.string.invalid_image_data), modifier = modifier)
    }
    // Still decoding: draw nothing, exactly as before the cache.
}
