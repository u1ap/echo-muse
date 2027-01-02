package jp.nuits.echomuse.ui

import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan

/** Tells what the user said from the white replies of Muse. */
private const val USER_CAPTION = 0xFF8FD3FF.toInt()

/** The captions of a call, with [userParts] in their own color. */
internal fun captionText(transcript: String, userParts: List<IntRange>): CharSequence = SpannableString(transcript).apply {
    for (part in userParts) {
        val end = minOf(part.last + 1, length)
        if (part.first < end) setSpan(ForegroundColorSpan(USER_CAPTION), part.first, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
}
