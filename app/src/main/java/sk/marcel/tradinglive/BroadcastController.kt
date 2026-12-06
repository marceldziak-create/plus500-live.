package sk.marcel.tradinglive

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.livekit.android.LiveKit
import io.livekit.android.events.RoomEvent
import io.livekit.android.events.collect
import io.livekit.android.room.Room
import io.livekit.android.room.track.screencapture.ScreenCaptureParams
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

data class BroadcastState(val text: Int = R.string.ready, val busy: Boolean = false, val live: Boolean = false, val viewers: Int = 0)

object BroadcastController {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutableState = MutableStateFlow(BroadcastState())
    val state = mutableState.asStateFlow()
    private var room: Room? = null
    private var connectionJob: Job? = null
    private var eventJob: Job? = null
    private var generation = 0
    private var stopping = false

    fun start(context: Context, session: Session, permissionData: Intent) {
        stop()
        val id = ++generation
        val current = LiveKit.create(context.applicationContext)
        room = current
        mutableState.value = BroadcastState(R.string.connecting, busy = true)
        connectionJob = scope.launch {
            eventJob = launch {
                current.events.collect { event ->
                    if (room !== current) return@collect
                    when (event) {
                        is RoomEvent.Disconnected -> stop(R.string.disconnected)
                        is RoomEvent.Reconnecting -> mutableState.value = mutableState.value.copy(text = R.string.reconnecting)
                        is RoomEvent.Reconnected -> mutableState.value = mutableState.value.copy(text = R.string.live, viewers = current.remoteParticipants.size)
                        is RoomEvent.ParticipantConnected, is RoomEvent.ParticipantDisconnected -> mutableState.value = mutableState.value.copy(viewers = current.remoteParticipants.size)
                        else -> Unit
                    }
                }
            }
            try {
                withTimeout(45_000) {
                    current.connect(session.serverUrl, session.token)
                    val enabled = current.localParticipant.setScreenShareEnabled(true, ScreenCaptureParams(
                        mediaProjectionPermissionResultData = permissionData,
                        notificationId = 9001,
                        notification = notification(context),
                        onStop = { scope.launch { if (room === current) stop() } }
                    ))
                    check(enabled)
                }
                if (id == generation) mutableState.value = BroadcastState(R.string.live, live = true, viewers = current.remoteParticipants.size)
            } catch (_: TimeoutCancellationException) {
                if (id == generation) stop(R.string.connection_failed)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (id == generation) stop(R.string.connection_failed)
            }
        }
    }

    fun stop(text: Int = R.string.stopped) {
        if (stopping) return
        stopping = true
        generation++
        val previous = room
        room = null
        eventJob?.cancel(); eventJob = null
        connectionJob?.cancel(); connectionJob = null
        try { previous?.disconnect() } finally { previous?.release(); mutableState.value = BroadcastState(text); stopping = false }
    }

    private fun notification(context: Context): Notification {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("live_screen", "Marcel Trading LIVE", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(context, 1, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val stop = PendingIntent.getBroadcast(context, 2, Intent(context, StopBroadcastReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return Notification.Builder(context, "live_screen")
            .setSmallIcon(R.drawable.ic_stat_live).setContentTitle("Marcel Trading LIVE")
            .setContentText(context.getString(R.string.live)).setContentIntent(open).setOngoing(true)
            .addAction(Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(context, R.drawable.ic_stat_live), context.getString(R.string.stop), stop).build()).build()
    }
}

class StopBroadcastReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) { BroadcastController.stop() }
}
