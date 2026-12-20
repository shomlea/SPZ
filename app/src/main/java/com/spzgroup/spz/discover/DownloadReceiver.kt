package com.spzgroup.spz.discover

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.spzgroup.spz.SpzApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

// Android calls this when one of our downloads finishes, even if the app is closed,
// so the file is saved in the library right away.
class DownloadReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as SpzApplication
        // goAsync keeps the receiver alive while the database is updated
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                app.discover.sync()
            } finally {
                pending.finish()
            }
        }
    }
}
