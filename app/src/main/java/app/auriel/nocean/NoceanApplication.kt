package app.auriel.nocean

import android.app.Application
import androidx.work.Configuration

class NoceanApplication : Application(), Configuration.Provider {
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().build()
}
