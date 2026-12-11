package app.pdfcutter

import android.app.Application
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import app.pdfcutter.data.InputRepository
import app.pdfcutter.data.SettingsStore
import app.pdfcutter.data.Storage
import app.pdfcutter.log.DebugLog
import app.pdfcutter.work.JobJournal
import app.pdfcutter.work.ProcessingService

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        SettingsStore.init(this)
        DebugLog.init(this)
        DebugLog.i("App", "Prozessstart")
        InputRepository.init(this)
        JobJournal.init(this)
        JobJournal.recover(this)
        Storage.clearInputCache(this)
        PDFBoxResourceLoader.init(this)
        ProcessingService.createChannels(this)
    }
}
