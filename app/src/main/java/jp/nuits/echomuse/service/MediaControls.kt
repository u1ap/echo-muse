package jp.nuits.echomuse.service

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import jp.nuits.muse.protocol.CommandFailure
import org.json.JSONObject

// Android grants session access to enabled notification listeners. No notification callbacks are needed.
class MediaAccessService : NotificationListenerService()

internal object MediaControls {
    val descriptions = mapOf(
        "media.play" to "Play or resume the active Android media player.",
        "media.pause" to "Pause the active Android media player.",
        "media.next" to "Skip to the next track in the active player.",
        "media.previous" to "Skip to the previous track in the active player.",
        "media.now_playing" to "Get playback state, track title and artist from the active player when available.",
    )

    fun hasAccess(context: Context): Boolean =
        context.getSystemService(NotificationManager::class.java)
            ?.isNotificationListenerAccessGranted(ComponentName(context, MediaAccessService::class.java)) == true

    internal fun <T> selectSession(sessions: List<T>, isPlaying: (T) -> Boolean): T? =
        sessions.firstOrNull(isPlaying) ?: sessions.firstOrNull()

    internal fun supportedActionMask(name: String): Long? = when (name) {
        "media.play" -> PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PLAY_PAUSE
        "media.pause" -> PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE
        "media.next" -> PlaybackState.ACTION_SKIP_TO_NEXT
        "media.previous" -> PlaybackState.ACTION_SKIP_TO_PREVIOUS
        else -> null
    }

    fun execute(context: Context, name: String): JSONObject {
        val manager = context.getSystemService(MediaSessionManager::class.java)
            ?: throw CommandFailure("unavailable", "media service unavailable")
        val controller = try {
            val sessions = manager.getActiveSessions(ComponentName(context, MediaAccessService::class.java))
            selectSession(sessions) { it.playbackState?.state == PlaybackState.STATE_PLAYING }
        } catch (_: SecurityException) {
            throw CommandFailure(CommandPermissions.REQUIRED, "Allow notification access for Echo Muse in Android Settings")
        } ?: throw CommandFailure("no_active_media_session", "no active media session")
        val state = controller.playbackState
        val payload = JSONObject().put("package", controller.packageName)
        if (name == "media.now_playing") {
            val metadata = controller.metadata
            val status = when (state?.state) {
                PlaybackState.STATE_PLAYING -> "playing"
                PlaybackState.STATE_PAUSED -> "paused"
                PlaybackState.STATE_STOPPED -> "stopped"
                PlaybackState.STATE_BUFFERING -> "buffering"
                PlaybackState.STATE_ERROR -> "error"
                else -> "unknown"
            }
            return payload.put("state", status)
                .put("title", metadata?.getString(MediaMetadata.METADATA_KEY_TITLE))
                .put("artist", metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST))
        }
        if (state == null) throw CommandFailure("unavailable", "playback state unavailable")
        if ((name == "media.play" && state.state == PlaybackState.STATE_PLAYING) ||
            (name == "media.pause" && state.state == PlaybackState.STATE_PAUSED)
        ) return payload.put("result", "already in requested state")
        val actionMask = supportedActionMask(name)
            ?: throw CommandFailure("unsupported", "unknown media command")
        if (state.actions and actionMask == 0L) throw CommandFailure("unsupported", "player does not support $name")
        val controls = controller.transportControls
        when (name) {
            "media.play" -> controls.play()
            "media.pause" -> controls.pause()
            "media.next" -> controls.skipToNext()
            "media.previous" -> controls.skipToPrevious()
        }
        return payload.put("result", "sent")
    }
}
