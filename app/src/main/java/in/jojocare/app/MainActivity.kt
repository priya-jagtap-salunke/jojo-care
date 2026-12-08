package `in`.jojocare.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import `in`.jojocare.app.ui.AdminApp
import `in`.jojocare.app.ui.AuthApp
import `in`.jojocare.app.ui.ClientApp
import `in`.jojocare.app.ui.EmployeeApp
import `in`.jojocare.app.ui.JojoTheme
import `in`.jojocare.app.ui.LocalApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val graph = (application as JojoApplication).graph
        setContent {
            var ready by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                graph.session.load()
                ready = true
            }
            JojoTheme {
                if (!ready) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                } else {
                    CompositionLocalProvider(LocalApp provides graph) {
                        val session by graph.session.current.collectAsStateWithLifecycle()
                        when (session?.role) {
                            "ADMIN" -> AdminApp()
                            "CLIENT" -> ClientApp()
                            "EMPLOYEE" -> EmployeeApp()
                            else -> AuthApp()
                        }
                    }
                }
            }
        }
    }
}
