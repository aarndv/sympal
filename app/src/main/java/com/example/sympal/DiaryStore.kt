package com.example.sympal

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.database.sqlite.transaction
import org.json.JSONObject

fun foodCatalog(context: Context): Map<String, List<String>> {
    val data = JSONObject(context.resources.openRawResource(R.raw.food_restrictions)
        .bufferedReader().use { it.readText() })
    return data.keys().asSequence().associateWith { key ->
        val foods = data.getJSONArray(key)
        List(foods.length()) { foods.getString(it) }
    }
}

class DiaryStore(context: Context, name: String? = "sympal.db") : SQLiteOpenHelper(context, name, null, 1) {
    override fun onConfigure(db: SQLiteDatabase) = db.setForeignKeyConstraintsEnabled(true)

    override fun onCreate(db: SQLiteDatabase) {
        val parent = "episodeId INTEGER NOT NULL REFERENCES Episode(id) ON DELETE CASCADE"
        db.execSQL("""CREATE TABLE Episode(id INTEGER PRIMARY KEY, patientName TEXT NOT NULL,
            mode TEXT NOT NULL, targetVisitDate TEXT NOT NULL, visitQuestions TEXT, createdAt TEXT NOT NULL)""")
        db.execSQL("""CREATE TABLE SymptomProfile(id INTEGER PRIMARY KEY, $parent, symptomName TEXT,
            onsetDate TEXT, typicalFrequency TEXT, knownTriggers TEXT, remediesTried TEXT)""")
        db.execSQL("""CREATE TABLE CareDirective(id INTEGER PRIMARY KEY, $parent, category TEXT,
            label TEXT, scheduleTime TEXT, polarity TEXT, foodCatalogKey TEXT, provenance TEXT)""")
        db.execSQL("""CREATE TABLE DailyLog(id INTEGER PRIMARY KEY, $parent, logDate TEXT NOT NULL,
            symptomSeverity INTEGER NOT NULL CHECK(symptomSeverity BETWEEN 1 AND 5),
            symptomDelta TEXT, anomalyNote TEXT, UNIQUE(episodeId, logDate))""")
        db.execSQL("""CREATE TABLE DirectiveLog(id INTEGER PRIMARY KEY,
            dailyLogId INTEGER NOT NULL REFERENCES DailyLog(id) ON DELETE CASCADE,
            directiveId INTEGER NOT NULL REFERENCES CareDirective(id) ON DELETE CASCADE,
            status TEXT, skipReasonChip TEXT, exceptionDishTag TEXT, UNIQUE(dailyLogId, directiveId))""")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) =
        error("Missing database migration from $oldVersion to $newVersion")

    fun resetDemoState() = writableDatabase.transaction {
        delete("Episode", "id=?", arrayOf(Marco.id.toString()))
        insertEpisode(Marco.episode, listOf(SymptomProfile(1, Marco.id, "Headache",
            "2026-12-18", "Daily", "Long shifts", "Rest")), Marco.directives)
        for (day in 1..9) {
            val (log, actions) = Marco.checkIn(day)
            insertDay(log, actions)
        }
    }

    fun createEpisode(episode: Episode, profiles: List<SymptomProfile>, care: List<CareDirective>) =
        writableDatabase.transaction { insertEpisode(episode, profiles, care) }

    private fun SQLiteDatabase.insertEpisode(e: Episode, profiles: List<SymptomProfile>, care: List<CareDirective>) {
        require(e.mode == Mode.POST_VISIT || care.isEmpty())
        require(e.createdAt <= e.targetVisitDate)
        execSQL("INSERT INTO Episode VALUES(?,?,?,?,?,?)", arrayOf<Any?>(e.id, e.patientName,
            e.mode.name, e.targetVisitDate, e.visitQuestions, e.createdAt))
        profiles.forEach {
            require(it.episodeId == e.id)
            execSQL("INSERT INTO SymptomProfile VALUES(?,?,?,?,?,?,?)", arrayOf<Any?>(it.id, e.id,
                it.symptomName, it.onsetDate, it.typicalFrequency, it.knownTriggers, it.remediesTried))
        }
        care.forEach {
            require(it.episodeId == e.id)
            execSQL("INSERT INTO CareDirective VALUES(?,?,?,?,?,?,?,?)", arrayOf<Any?>(it.id, e.id,
                it.category.name, it.label, it.scheduleTime, it.polarity.name, it.foodCatalogKey, it.provenance))
        }
    }

    fun saveDay(day: DailyLog, actions: List<DirectiveLog>) = writableDatabase.transaction {
        delete("DailyLog", "episodeId=? AND logDate=?", arrayOf(day.episodeId.toString(), day.logDate))
        insertDay(day, actions)
    }

    private fun SQLiteDatabase.insertDay(day: DailyLog, actions: List<DirectiveLog>) {
        require(rawQuery("SELECT 1 FROM Episode WHERE id=? AND ? BETWEEN createdAt AND targetVisitDate",
            arrayOf(day.episodeId.toString(), day.logDate)).use { it.moveToFirst() })
        execSQL("INSERT INTO DailyLog VALUES(?,?,?,?,?,?)", arrayOf<Any?>(day.id, day.episodeId,
            day.logDate, day.symptomSeverity, day.symptomDelta.name, day.anomalyNote))
        actions.forEach {
            require(it.dailyLogId == day.id)
            require(rawQuery("SELECT 1 FROM CareDirective WHERE id=? AND episodeId=?",
                arrayOf(it.directiveId.toString(), day.episodeId.toString())).use { c -> c.moveToFirst() })
            execSQL("INSERT INTO DirectiveLog VALUES(?,?,?,?,?,?)", arrayOf<Any?>(it.id, day.id,
                it.directiveId, it.status.name, it.skipReasonChip, it.exceptionDishTag))
        }
    }

    fun read(id: Long): Diary? = readableDatabase.transaction {
        fun <T> rows(sql: String, decode: Cursor.() -> T) =
            rawQuery(sql, arrayOf(id.toString())).use { c ->
                buildList { while (c.moveToNext()) add(c.decode()) }
            }
        val episode = rows("SELECT * FROM Episode WHERE id=?") {
            Episode(id, getString(1), Mode.valueOf(getString(2)), getString(3), getString(4), getString(5))
        }.singleOrNull() ?: return@transaction null
        val profiles = rows("SELECT * FROM SymptomProfile WHERE episodeId=?") {
            SymptomProfile(getLong(0), id, getString(2), getString(3), getString(4), getString(5), getString(6))
        }
        val care = rows("SELECT * FROM CareDirective WHERE episodeId=?") {
            CareDirective(getLong(0), id, Category.valueOf(getString(2)), getString(3),
                getString(4), Polarity.valueOf(getString(5)), getString(6), getString(7))
        }
        val days = rows("SELECT * FROM DailyLog WHERE episodeId=? ORDER BY logDate") {
            DailyLog(getLong(0), id, getString(2), getInt(3), Delta.valueOf(getString(4)), getString(5))
        }
        val entries = rows("""SELECT a.* FROM DirectiveLog a JOIN DailyLog d ON a.dailyLogId=d.id
            WHERE d.episodeId=? ORDER BY d.logDate, a.directiveId""") {
            DirectiveLog(getLong(0), getLong(1), getLong(2), Status.valueOf(getString(3)), getString(4), getString(5))
        }
        Diary(episode, profiles, care, days, entries)
    }
}
