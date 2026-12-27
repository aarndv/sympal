package com.example.sympal

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.sympal.ui.SymPalApp
import com.example.sympal.ui.theme.SympalTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val model by viewModels<SymPalViewModel>()
    private var requestedTime: String? = null
    fun enable(time: String) {
        if (Reminders.permitted(this)) model.reminders(time)
        else {
            requestedTime = time
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    private var scheduled = false
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        val time = requestedTime
        requestedTime = null
        if (it && time != null) model.reminders(time)
        else if (it) notifyTest() else toast("Allow notifications in Settings to receive reminders.")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        requestedTime = savedInstanceState?.getString("requestedTime")
        scheduled = savedInstanceState?.getBoolean("scheduled") ?: false
        Reminders.register(this)
        setContent {
            SympalTheme {
                SymPalApp(
                    model = model,
                    onEnableReminders = ::enable,
                    onNotifyTest = { isScheduled ->
                        scheduled = isScheduled
                        if (Reminders.permitted(this)) notifyTest()
                        else permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                )
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    while (true) {
                        model.refreshClock()
                        delay(60000L - System.currentTimeMillis() % 60000L)
                    }
                }
                model.state.collect { state ->
                    state.pdf?.let {
                        model.shared()
                        startActivity(Intent.createChooser(BriefPdfGenerator.share(this@MainActivity, it), "Share brief"))
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("requestedTime", requestedTime)
        outState.putBoolean("scheduled", scheduled)
        super.onSaveInstanceState(outState)
    }

    private fun notifyTest() {
        if (scheduled) {
            Reminders.schedule(this, DemoDiary.episode, Reminders.MEDICATION, System.currentTimeMillis() + 60000, 1)
            toast("Medication reminder scheduled. Android may delay delivery.")
        } else {
            toast(if (Reminders.post(this, Reminders.DAILY)) "Check-in notification posted" else "Check notification settings")
        }
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}
