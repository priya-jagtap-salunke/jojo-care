package `in`.jojocare.app

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat

class ShiftSessionService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = NotificationCompat.Builder(this, "shift")
            .setContentTitle("JOJO CARE work session")
            .setContentText("Recording is on because you accepted the monitoring policy.")
            .setSmallIcon(R.drawable.ic_stat)
            .setOngoing(true)
            .build()
        ServiceCompat.startForeground(this, 7, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        if (WorkClock.startedAt == 0L) WorkClock.begin()
        return START_STICKY
    }
}
