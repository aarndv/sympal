package com.example.sympal

import org.json.JSONObject
import android.content.Context
import android.database.Cursor
import net.zetetic.database.sqlcipher.SQLiteDatabase
import net.zetetic.database.sqlcipher.SQLiteOpenHelper

private fun <T> SQLiteDatabase.transaction(block: SQLiteDatabase.() -> T): T {
    beginTransaction()
    try {
        val result = block()
        setTransactionSuccessful()
        return result
    } finally {
        endTransaction()
    }
}


fun foodCatalog(context: Context): Map<String, List<String>> {
    val data = JSONObject(context.resources.openRawResource(R.raw.food_restrictions)
        .bufferedReader().use { it.readText() })
    return data.keys().asSequence().associateWith { key ->
        val foods = data.getJSONArray(key)
        List(foods.length()) { foods.getString(it) }
    }
}

class DiaryStore(private val context: Context, private val name: String? = "diary.db") :
    SQLiteOpenHelper(context, name, Secrets.database(context, name), null, 2, 0,
        { _, exception -> throw exception }, null, false) {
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
        // The helper commits onCreate before onOpen. Preserve the original until then.
        val legacy = context.getDatabasePath("sympal.db")
        if (name == "diary.db" && legacy.exists()) {
            android.database.sqlite.SQLiteDatabase.openDatabase(legacy.path, null,
                android.database.sqlite.SQLiteDatabase.OPEN_READONLY).use { old ->
                for (table in listOf("Episode", "SymptomProfile", "CareDirective", "DailyLog", "DirectiveLog")) {
                    old.rawQuery("SELECT * FROM $table", null).use { c ->
                        val params = List(c.columnCount) { "?" }.joinToString()
                        while (c.moveToNext()) {
                            db.execSQL("INSERT INTO $table VALUES($params)", Array<Any?>(c.columnCount) {
                                if (c.getType(it) == Cursor.FIELD_TYPE_INTEGER) c.getLong(it) else c.getString(it)
                            })
                        }
                    }
                }
            }
        }
        db.execSQL("ALTER TABLE Episode ADD COLUMN phase TEXT NOT NULL DEFAULT 'ACTIVE'")
        db.execSQL("ALTER TABLE Episode ADD COLUMN closedAt TEXT")
        db.execSQL("ALTER TABLE Episode ADD COLUMN reminderTime TEXT")
        db.execSQL("ALTER TABLE Episode ADD COLUMN prompts TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE CareDirective ADD COLUMN startsOn TEXT NOT NULL DEFAULT ''")
        onUpgrade(db, 1, 2)
    }

    override fun onOpen(db: SQLiteDatabase) {
        if (name == "diary.db" && context.getDatabasePath("sympal.db").exists()) {
            context.deleteDatabase("sympal.db")
        }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        require(oldVersion == 1 && newVersion == 2)
        db.execSQL("ALTER TABLE Episode ADD COLUMN instructions TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE Episode ADD COLUMN questionOverrides TEXT NOT NULL DEFAULT '{}'")
        db.execSQL("ALTER TABLE CareDirective ADD COLUMN endsOn TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE DailyLog ADD COLUMN responses TEXT NOT NULL DEFAULT '{}'")
    }

    private fun Cursor.strings(index: Int): Map<String, String> {
        val json = JSONObject(getString(index))
        return json.keys().asSequence().associateWith { json.getString(it) }
    }

    fun ensureDemoState() {
        val demo = read(DemoDiary.id) ?: return resetDemoState()
        // Upgrade the original demo once, keeping saved check-ins and plan edits.
        if (demo.episode.patientName != "Marco") return
        writableDatabase.transaction {
            execSQL("UPDATE Episode SET patientName=? WHERE id=?",
                arrayOf<Any>(DemoDiary.episode.patientName, DemoDiary.id))
            insertCare(DemoDiary.id, DemoDiary.additionalReminders.filterNot { reminder ->
                demo.directives.any { item ->
                    item.id == reminder.id || (item.category == reminder.category &&
                        (item.label.equals(reminder.label, ignoreCase = true) ||
                            (reminder.foodCatalogKey != null && item.foodCatalogKey == reminder.foodCatalogKey)))
                }
            })
        }
    }

    fun resetDemoState() = writableDatabase.transaction {
        delete("Episode", "id=?", arrayOf(DemoDiary.id.toString()))
        insertEpisode(DemoDiary.episode, listOf(SymptomProfile(1, DemoDiary.id, "Headache",
            "2026-12-18", "Daily", "Long shifts", "Rest")), DemoDiary.directives)
        for (day in 1..9) {
            val (log, actions) = DemoDiary.checkIn(day)
            insertDay(log, actions)
        }
    }

    fun startDiary(episode: Episode, profile: SymptomProfile, severity: Int,
                   care: List<CareDirective> = emptyList()) = writableDatabase.transaction {
        require(episode.id != DemoDiary.id && episode.createdAt <= localDate())
        insertEpisode(episode, listOf(profile), care)
        insertDay(DailyLog(recordId(), episode.id, episode.createdAt, severity, Delta.UNCHANGED), emptyList())
    }

    fun createEpisode(episode: Episode, profiles: List<SymptomProfile>, care: List<CareDirective>) =
        writableDatabase.transaction { insertEpisode(episode, profiles, care) }

    private fun SQLiteDatabase.insertEpisode(e: Episode, profiles: List<SymptomProfile>, care: List<CareDirective>) {
        require(e.mode == Mode.POST_VISIT || care.isEmpty())
        require(e.patientName.isNotBlank() && e.dates().isNotEmpty())
        require(e.reminderTime == null || (e.mode == Mode.POST_VISIT && validTime(e.reminderTime)))
        execSQL("INSERT INTO Episode VALUES(?,?,?,?,?,?,?,?,?,?,?,?)", arrayOf<Any?>(e.id, e.patientName,
            e.mode.name, e.targetVisitDate, e.visitQuestions, e.createdAt, e.phase.name, e.closedAt, e.reminderTime, e.prompts,
            e.instructions, JSONObject(e.questionOverrides).toString()))
        profiles.forEach {
            require(it.episodeId == e.id)
            execSQL("INSERT INTO SymptomProfile VALUES(?,?,?,?,?,?,?)", arrayOf<Any?>(it.id, e.id,
                it.symptomName, it.onsetDate, it.typicalFrequency, it.knownTriggers, it.remediesTried))
        }
        insertCare(e.id, care)
    }

    private fun SQLiteDatabase.insertCare(episodeId: Long, care: List<CareDirective>) {
        care.forEach {
            require(it.episodeId == episodeId && it.label.isNotBlank())
            require(it.category != Category.MEDICATION || validTime(it.scheduleTime))
            execSQL("INSERT INTO CareDirective VALUES(?,?,?,?,?,?,?,?,?,?)", arrayOf<Any?>(it.id, episodeId,
                it.category.name, it.label, it.scheduleTime, it.polarity.name, it.foodCatalogKey, it.provenance, it.startsOn, it.endsOn))
        }
    }

    private fun Cursor.episode() = Episode(getLong(0), getString(1), Mode.valueOf(getString(2)),
        getString(3), getString(4), getString(5), Phase.valueOf(getString(6)), getString(7),
        getString(8), getString(9), getString(10), strings(11))

    fun episodes(): List<Episode> = readableDatabase.rawQuery(
        "SELECT * FROM Episode ORDER BY createdAt DESC, patientName", emptyArray<String>()).use { c ->
        buildList { while (c.moveToNext()) add(c.episode()) }
    }

    private fun SQLiteDatabase.episodeById(id: Long) =
        rawQuery("SELECT * FROM Episode WHERE id=?", arrayOf(id.toString())).use {
            check(it.moveToFirst())
            it.episode()
        }

    fun confirm(id: Long, draft: Draft, start: String) = writableDatabase.transaction {
        val e = episodeById(id)
        require(e.mode == Mode.POST_VISIT && e.phase == Phase.ACTIVE && start in e.dates())
        require(draft.directives.isNotEmpty())
        val catalog = foodCatalog(context)
        val care = draft.directives.map {
            if (it.category == Category.FOOD_RESTRICTION) require(it.foodCatalogKey in catalog)
            require(it.label.isNotBlank() && it.label.length <= 160)
            it.copy(id = recordId(), episodeId = id, startsOn = start)
        }
        val existing = read(id)!!.directives
        val all = existing + care
        require(all.distinctBy { Triple(it.category, it.label.trim().lowercase(), it.scheduleTime) }.size == all.size) {
            "Review repeated care instructions."
        }
        insertCare(id, care)
        if (draft.questions.isNotEmpty()) execSQL("UPDATE Episode SET prompts=? WHERE id=?",
            arrayOf<Any>(draft.questions.joinToString("\n"), id))
    }

    fun updatePlan(id: Long, plan: CarePlan) = writableDatabase.transaction {
        val diary = requireNotNull(read(id))
        val e = diary.episode
        require(e.phase == Phase.ACTIVE)
        val items = plan.itemsFor(e)
        val existing = diary.directives.associateBy { it.id }
        val locked = diary.entries.filter { it.status != Status.UNLOGGED }.map { it.directiveId }.toSet()
        for (old in existing.values) {
            val item = items.find { it.id == old.id }
            if (item == old) continue
            if (old.id in locked) {
                require(item != null && old.copy(endsOn = item.endsOn) == item)
                val logged = diary.entries.filter { it.directiveId == old.id && it.status != Status.UNLOGGED }
                require(logged.all { entry -> item.applies(diary.days.first { it.id == entry.dailyLogId }.logDate) })
                execSQL("UPDATE CareDirective SET endsOn=? WHERE id=?", arrayOf<Any>(item.endsOn, item.id))
            } else {
                delete("CareDirective", "id=? AND episodeId=?", arrayOf(old.id.toString(), id.toString()))
            }
        }
        insertCare(id, items.filter { it.id !in locked && existing[it.id] != it })
        execSQL("UPDATE Episode SET instructions=?, prompts=?, questionOverrides=? WHERE id=?",
            arrayOf<Any>(plan.instructions, plan.questions, JSONObject(plan.overrides).toString(), id))
    }

    fun setQuestionOverride(id: Long, date: String, questions: String) = writableDatabase.transaction {
        val e = episodeById(id)
        require(e.phase == Phase.ACTIVE && date in e.dates())
        val updated = e.questionOverrides + (date to questions)
        execSQL("UPDATE Episode SET questionOverrides=? WHERE id=?",
            arrayOf<Any>(JSONObject(updated).toString(), id))
    }

    fun updateDetails(id: Long, visitQuestions: String, knownTriggers: String, remediesTried: String) =
        writableDatabase.transaction {
            val e = episodeById(id)
            require(e.phase == Phase.ACTIVE && id != DemoDiary.id)
            execSQL("UPDATE Episode SET visitQuestions=? WHERE id=?", arrayOf<Any>(visitQuestions.trim(), id))
            execSQL("UPDATE SymptomProfile SET knownTriggers=?, remediesTried=? WHERE episodeId=?",
                arrayOf<Any>(knownTriggers.trim(), remediesTried.trim(), id))
        }

    fun transitionToPostVisit(id: Long, targetVisitDate: String, plan: CarePlan) = writableDatabase.transaction {
        val diary = requireNotNull(read(id))
        val e = diary.episode
        require(e.phase == Phase.ACTIVE && e.mode == Mode.PRE_VISIT && id != DemoDiary.id)
        val minDate = maxOf(e.createdAt, diary.days.lastOrNull()?.logDate ?: e.createdAt)
        require(targetVisitDate >= minDate) { "Choose a follow-up visit date on or after $minDate." }
        val updated = e.copy(mode = Mode.POST_VISIT, targetVisitDate = targetVisitDate,
            instructions = plan.instructions, prompts = plan.questions, questionOverrides = plan.overrides)
        updated.dates()
        val items = plan.itemsFor(updated)
        execSQL("UPDATE Episode SET mode=?, targetVisitDate=?, instructions=?, prompts=?, questionOverrides=? WHERE id=?",
            arrayOf<Any>(Mode.POST_VISIT.name, targetVisitDate, plan.instructions, plan.questions,
                JSONObject(plan.overrides).toString(), id))
        insertCare(id, items)
    }

    fun changePhase(id: Long, phase: Phase) = writableDatabase.transaction {
        val e = episodeById(id)
        require(id != DemoDiary.id)
        val end = if (phase == Phase.ACTIVE) null else e.closedAt ?: maxOf(e.createdAt, minOf(localDate(), e.targetVisitDate))
        execSQL("UPDATE Episode SET phase=?, closedAt=? WHERE id=?", arrayOf<Any?>(phase.name, end, id))
    }

    fun reminders(id: Long, time: String?) = writableDatabase.transaction {
        val e = episodeById(id)
        require(e.phase == Phase.ACTIVE && e.mode == Mode.POST_VISIT && id != DemoDiary.id)
        require(time == null || validTime(time))
        execSQL("UPDATE Episode SET reminderTime=? WHERE id=?", arrayOf<Any?>(time, id))
    }

    fun saveDay(day: DailyLog, actions: List<DirectiveLog>) = writableDatabase.transaction {
        val e = episodeById(day.episodeId)
        require(e.phase == Phase.ACTIVE && day.logDate in e.dates())
        require(e.id == DemoDiary.id || day.logDate <= localDate())
        delete("DailyLog", "episodeId=? AND logDate=?", arrayOf(day.episodeId.toString(), day.logDate))
        insertDay(day, actions)
        // A backdated edit changes the comparison for the following entry too.
        val logs = read(e.id)!!.days
        logs.forEachIndexed { index, log ->
            val previous = logs.getOrNull(index - 1)?.symptomSeverity ?: log.symptomSeverity
            val delta = when {
                log.symptomSeverity < previous -> Delta.BETTER
                log.symptomSeverity > previous -> Delta.WORSE
                else -> Delta.UNCHANGED
            }
            if (delta != log.symptomDelta) execSQL("UPDATE DailyLog SET symptomDelta=? WHERE id=?",
                arrayOf<Any>(delta.name, log.id))
        }
    }

    private fun SQLiteDatabase.insertDay(day: DailyLog, actions: List<DirectiveLog>) {
        require(rawQuery("SELECT 1 FROM Episode WHERE id=? AND ? BETWEEN createdAt AND targetVisitDate",
            arrayOf(day.episodeId.toString(), day.logDate)).use { it.moveToFirst() })
        execSQL("INSERT INTO DailyLog VALUES(?,?,?,?,?,?,?)", arrayOf<Any?>(day.id, day.episodeId,
            day.logDate, day.symptomSeverity, day.symptomDelta.name, day.anomalyNote, JSONObject(day.responses).toString()))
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
            episode()
        }.singleOrNull() ?: return@transaction null
        val profiles = rows("SELECT * FROM SymptomProfile WHERE episodeId=?") {
            SymptomProfile(getLong(0), id, getString(2), getString(3), getString(4), getString(5), getString(6))
        }
        val care = rows("SELECT * FROM CareDirective WHERE episodeId=?") {
            CareDirective(getLong(0), id, Category.valueOf(getString(2)), getString(3),
                getString(4), Polarity.valueOf(getString(5)), getString(6), getString(7), getString(8), getString(9))
        }
        val days = rows("SELECT * FROM DailyLog WHERE episodeId=? ORDER BY logDate") {
            DailyLog(getLong(0), id, getString(2), getInt(3), Delta.valueOf(getString(4)), getString(5), strings(6))
        }
        val entries = rows("""SELECT a.* FROM DirectiveLog a JOIN DailyLog d ON a.dailyLogId=d.id
            WHERE d.episodeId=? ORDER BY d.logDate, a.directiveId""") {
            DirectiveLog(getLong(0), getLong(1), getLong(2), Status.valueOf(getString(3)), getString(4), getString(5))
        }
        Diary(episode, profiles, care, days, entries)
    }
}
