package dev.daymark

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.Signature
import androidx.room.Room
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UpgradeTest {
    @Test
    @Suppress("DEPRECATION")
    fun updaterRequiresSameSignerPackageAndHigherBuild() {
        fun info(build: Int, key: Int = 1, id: String = "dev.daymark") =
            PackageInfo().apply {
                packageName = id
                versionName = "2.2.0"
                longVersionCode = build.toLong()
                signatures = arrayOf(Signature(byteArrayOf(key.toByte())))
            }
        val old = info(27)
        assertTrue(validUpdate(old, info(29), "v2.2.0"))
        assertFalse(validUpdate(old, info(29, 2), "v2.2.0"))
        assertFalse(validUpdate(old, info(29, id = "other.app"), "v2.2.0"))
        assertFalse(validUpdate(old, info(27), "v2.2.0"))
        assertFalse(validUpdate(old, info(29), "v2.3.0"))
    }

    @Test
    fun backupsPreserveProgressAndReadLegacyJson() {
        val context = RuntimeEnvironment.getApplication()
        runBlocking(kotlinx.coroutines.Dispatchers.IO) {
            val dao = context.database().store()
            val original = context.snapshot()
            try {
                context.restore(
                    """{"version":1,"habits":[{"id":"a","name":"Read","kind":"Habit","note":"","start":100,"rule":"Days","interval":1,"weekdays":"1234567","times":"","archived":false}],"marks":[],"counters":[]}"""
                )
                val legacy = dao.habits().first().single()
                assertEquals(1, legacy.goal)
                val updated =
                    legacy.copy(target = 8, unit = "cups", weekly = 5, stock = 21, paused = "80:97")
                dao.save(updated)
                dao.save(Mark("a", 100, "", "Partial", 3))
                val backup = context.snapshot()
                dao.clearMarks()
                context.restore(backup)
                assertEquals(updated, dao.habits().first().single())
                assertEquals(3, dao.marks().first().single().amount)
            } finally {
                context.restore(original)
            }
        }
    }

    @Test
    fun preserveVersionOne() {
        val context = RuntimeEnvironment.getApplication()
        val name = "legacy.db"
        context.deleteDatabase(name)
        context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { db ->
            db.execSQL(
                "CREATE TABLE Habit(id TEXT NOT NULL PRIMARY KEY,name TEXT NOT NULL,kind TEXT NOT NULL,note TEXT NOT NULL,start INTEGER NOT NULL,end INTEGER,rule TEXT NOT NULL,interval INTEGER NOT NULL,weekdays TEXT NOT NULL,times TEXT NOT NULL,archived INTEGER NOT NULL,stopped INTEGER)"
            )
            db.execSQL(
                "CREATE TABLE Mark(habit TEXT NOT NULL,day INTEGER NOT NULL,slot TEXT NOT NULL,status TEXT NOT NULL,PRIMARY KEY(habit,day,slot))"
            )
            db.execSQL(
                "CREATE TABLE Counter(id TEXT NOT NULL PRIMARY KEY,name TEXT NOT NULL,since INTEGER NOT NULL,best INTEGER NOT NULL)"
            )
            db.execSQL(
                "INSERT INTO Habit VALUES ('a','Read','Habit','',100,NULL,'Days',1,'1234567','',0,NULL)"
            )
            db.execSQL("INSERT INTO Mark VALUES ('a',100,'','Done')")
            db.execSQL("INSERT INTO Counter VALUES ('b','Running',100,12)")
            db.version = 1
        }
        val migrated =
            Room.databaseBuilder(context, DayDb::class.java, name).addMigrations(upgrade).build()
        try {
            runBlocking {
                val dao = migrated.store()
                val h = dao.habits().first().single()
                assertEquals(1, h.goal)
                assertEquals(1, History(listOf(h), dao.marks().first(), 100).streak(h).first)
                assertEquals(12L, dao.counters().first().single().best)
                dao.save(h.copy(target = 8, weekly = 3))
                assertEquals(8, dao.habits().first().single().goal)
            }
        } finally {
            migrated.close()
        }
    }
}
