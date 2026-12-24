package dev.cubewhy.notesapp.core

import android.app.Application
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import dev.cubewhy.notesapp.data.AutoBackupWorker
import dev.cubewhy.notesapp.notify.NotificationChannels
import dev.cubewhy.notesapp.widget.NoteWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

class NotesApp : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        NotificationChannels.ensureCreated(this)

        appScope.launch {
            container.repository.dataVersion.drop(1).collect {
                NoteWidgetProvider.requestUpdateAll(this@NotesApp)
            }
        }

        val settings = container.preferences.settings.value
        if (settings.autoBackupEnabled && settings.backupDirUri != null) {
            AutoBackupWorker.schedule(this, true)
        }
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .components {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    add(ImageDecoderDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
            }
            .crossfade(true)
            .build()
    }
}
