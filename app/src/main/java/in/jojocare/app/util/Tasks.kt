package `in`.jojocare.app.util

import android.content.Context
import androidx.core.content.ContextCompat
import com.google.android.gms.tasks.Task
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

suspend fun <T> Task<T>.awaitTask(): T? = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { result -> if (cont.isActive) cont.resume(result) }
    addOnFailureListener { if (cont.isActive) cont.resumeWithException(it) }
}

suspend fun <T> ListenableFuture<T>.awaitFuture(context: Context): T = suspendCancellableCoroutine { cont ->
    addListener({
        try {
            if (cont.isActive) cont.resume(get())
        } catch (e: Exception) {
            if (cont.isActive) cont.resumeWithException(e)
        }
    }, ContextCompat.getMainExecutor(context))
}
