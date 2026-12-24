package app.allinus

import android.app.Application
import app.allinus.data.AppDatabase
import app.allinus.data.LedgerRepository
import app.allinus.notify.ReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AllInUsApp : Application() {
    lateinit var repository: LedgerRepository
        private set

    override fun onCreate() {
        super.onCreate()
        repository = LedgerRepository(AppDatabase.get(this))
        CoroutineScope(Dispatchers.IO).launch {
            repository.ensureSeeded()
            ReminderScheduler.rescheduleAll(this@AllInUsApp)
        }
    }
}
