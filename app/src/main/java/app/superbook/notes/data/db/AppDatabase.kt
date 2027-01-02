package app.superbook.notes.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        NoteEntity::class,
        NotebookEntity::class,
        AttachmentEntity::class,
        ReminderEntity::class,
        CountdownEntity::class,
        RestoreTxnEntity::class,
        TagEntity::class,
        NoteTagEntity::class,
        TemplateEntity::class,
        NoteHistoryEntity::class,
    ],
    version = 10,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun notes(): NoteDao
    abstract fun notebooks(): NotebookDao
    abstract fun attachments(): AttachmentDao
    abstract fun reminders(): ReminderDao
    abstract fun countdowns(): CountdownDao
    abstract fun restoreTxns(): RestoreTxnDao
    abstract fun tags(): TagDao
    abstract fun noteTags(): NoteTagDao
    abstract fun templates(): TemplateDao
    abstract fun noteHistory(): NoteHistoryDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN backgroundPath TEXT")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN favoritedAt INTEGER")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_notes_favoritedAt ON notes(favoritedAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_notes_createdAt ON notes(createdAt)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS tags (
                        uuid TEXT NOT NULL PRIMARY KEY,
                        name TEXT NOT NULL,
                        nameKey TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_tags_nameKey ON tags(nameKey)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS note_tags (
                        noteUuid TEXT NOT NULL,
                        tagUuid TEXT NOT NULL,
                        PRIMARY KEY(noteUuid, tagUuid)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_note_tags_tagUuid ON note_tags(tagUuid)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_note_tags_noteUuid ON note_tags(noteUuid)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS templates (
                        uuid TEXT NOT NULL PRIMARY KEY,
                        name TEXT NOT NULL,
                        bodyJson TEXT NOT NULL,
                        builtIn INTEGER NOT NULL,
                        sortOrder INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notebooks ADD COLUMN recoverySalt BLOB")
                db.execSQL("ALTER TABLE notebooks ADD COLUMN recoveryWrappedDek BLOB")
                db.execSQL("ALTER TABLE notebooks ADD COLUMN recoveryKdfIterations INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN archivedAt INTEGER")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_notes_archivedAt ON notes(archivedAt)")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS note_history (
                        uuid TEXT NOT NULL PRIMARY KEY,
                        noteUuid TEXT NOT NULL,
                        title TEXT NOT NULL,
                        bodyJson TEXT NOT NULL,
                        savedAt INTEGER NOT NULL,
                        encrypted INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_note_history_noteUuid ON note_history(noteUuid)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_note_history_savedAt ON note_history(savedAt)")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notebooks ADD COLUMN pinnedAt INTEGER")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tags ADD COLUMN color TEXT")
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notebooks ADD COLUMN color TEXT")
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE templates ADD COLUMN pinnedAt INTEGER")
            }
        }

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "superbook.db")
                .addMigrations(
                    MIGRATION_1_2,
                    MIGRATION_2_3,
                    MIGRATION_3_4,
                    MIGRATION_4_5,
                    MIGRATION_5_6,
                    MIGRATION_6_7,
                    MIGRATION_7_8,
                    MIGRATION_8_9,
                    MIGRATION_9_10,
                )
                .build()

        fun inMemory(context: Context): AppDatabase =
            Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
                .allowMainThreadQueries()
                .build()
    }
}
