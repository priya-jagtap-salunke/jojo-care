package `in`.jojocare.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import coil.ImageLoader
import `in`.jojocare.app.data.ApiClient
import `in`.jojocare.app.data.Repository
import `in`.jojocare.app.data.SessionStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class AppGraph(context: android.content.Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val session = SessionStore(context)
    val api = ApiClient(session)
    val repo = Repository(api)
    val images: ImageLoader = ImageLoader.Builder(context).okHttpClient(api.http).crossfade(true).build()
}

object WorkClock {
    var startedAt: Long = 0
    var foregroundMs: Long = 0
    private var mark: Long = 0

    fun begin() {
        startedAt = System.currentTimeMillis()
        foregroundMs = 0
        mark = startedAt
    }

    fun onForeground() {
        if (startedAt > 0 && mark == 0L) mark = System.currentTimeMillis()
    }

    fun onBackground() {
        if (mark > 0) {
            foregroundMs += System.currentTimeMillis() - mark
            mark = 0
        }
    }

    fun jojoSeconds(): Int {
        val extra = if (mark > 0) System.currentTimeMillis() - mark else 0
        return ((foregroundMs + extra) / 1000).toInt()
    }
}

class JojoApplication : Application() {
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(this)
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) = WorkClock.onForeground()
            override fun onStop(owner: LifecycleOwner) = WorkClock.onBackground()
        })
        val channel = NotificationChannel("shift", "Work session", NotificationManager.IMPORTANCE_LOW)
        channel.description = "Visible while a consented JOJO CARE work session is recording."
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }
}
