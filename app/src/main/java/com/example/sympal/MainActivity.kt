package com.example.sympal

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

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
        val screen = DebugTestScreen(this, model) {
            scheduled = it
            if (Reminders.permitted(this)) notifyTest()
            else permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContentView(screen)
        ViewCompat.setOnApplyWindowInsetsListener(screen) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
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
                    screen.render(state)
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
            Reminders.schedule(this, Marco.episode, Reminders.MEDICATION, System.currentTimeMillis() + 60000, 1)
            toast("Medication reminder scheduled. Android may delay delivery.")
        } else {
            toast(if (Reminders.post(this, Reminders.DAILY)) "Check-in notification posted" else "Check notification settings")
        }
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}
