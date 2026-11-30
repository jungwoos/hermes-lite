package com.ssunday.hermeslite

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.content.IntentCompat
import com.ssunday.hermeslite.ui.App

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Notifier.channels(this)
        // A recreated activity gets the same intent again; what it shared is already in the view model.
        if (savedInstanceState == null) receive(intent)
        setContent { App(vm) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receive(intent)
    }

    override fun onStart() {
        super.onStart()
        vm.visible = true
        // The socket rarely survives a long stay in the background; pick it back up without being asked.
        if (vm.ui.value.lost && !vm.ui.value.busy) vm.reconnect()
        Notifier.clear(this)
    }

    override fun onStop() {
        super.onStop()
        vm.visible = false
    }

    /** Text and files shared from another app land in the composer of a chat. */
    private fun receive(intent: Intent?) {
        val uris = when (intent?.action) {
            Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
            Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            else -> return
        }
        vm.share(intent.getStringExtra(Intent.EXTRA_TEXT), uris)
    }
}
