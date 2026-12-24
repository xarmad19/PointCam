package com.pointcam.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        PhotoEntity::class,
        OverlayTemplateEntity::class,
        NotePresetEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class PointCamDatabase : RoomDatabase() {
    abstract fun photoDao(): PhotoDao
    abstract fun overlayTemplateDao(): OverlayTemplateDao
    abstract fun notePresetDao(): NotePresetDao

    companion object {
        @Volatile
        private var INSTANCE: PointCamDatabase? = null

        fun getInstance(context: Context): PointCamDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE photos ADD COLUMN mediaType TEXT NOT NULL DEFAULT 'PHOTO'")
            }
        }

        private fun buildDatabase(context: Context): PointCamDatabase {
            return Room.databaseBuilder(
                context,
                PointCamDatabase::class.java,
                "pointcam.db"
            )
                .addMigrations(MIGRATION_1_2)
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        super.onCreate(db)
                        CoroutineScope(Dispatchers.IO).launch {
                            seedDefaults(getInstance(context))
                        }
                    }
                })
                .build()
        }

        suspend fun ensureSeeded(db: PointCamDatabase) {
            if (db.overlayTemplateDao().count() == 0) {
                seedTemplates(db.overlayTemplateDao())
            }
            if (db.notePresetDao().count() == 0) {
                seedNotes(db.notePresetDao())
            }
        }

        private suspend fun seedDefaults(db: PointCamDatabase) {
            seedTemplates(db.overlayTemplateDao())
            seedNotes(db.notePresetDao())
        }

        private suspend fun seedTemplates(dao: OverlayTemplateDao) {
            val darkConfig = OverlayConfig(
                backgroundStyle = BackgroundStyle.DARK,
                backgroundColorHex = 0xFF12151C,
                textColorHex = 0xFFFFFFFF,
                transparencyPercent = 76
            )
            val lightConfig = OverlayConfig(
                backgroundStyle = BackgroundStyle.LIGHT,
                backgroundColorHex = 0xFFF8F9FA,
                textColorHex = 0xFF14171F,
                transparencyPercent = 85
            )
            val glassConfig = OverlayConfig(
                backgroundStyle = BackgroundStyle.GLASS,
                backgroundColorHex = 0xFF1E293B,
                textColorHex = 0xFFFFFFFF,
                transparencyPercent = 48,
                cornerRadiusDp = 20f
            )
            dao.insert(
                OverlayTemplateEntity(
                    name = "Professional Dark",
                    isBuiltIn = true,
                    configJson = darkConfig.toJson()
                )
            )
            dao.insert(
                OverlayTemplateEntity(
                    name = "Clean Light",
                    isBuiltIn = true,
                    configJson = lightConfig.toJson()
                )
            )
            dao.insert(
                OverlayTemplateEntity(
                    name = "Glass",
                    isBuiltIn = true,
                    configJson = glassConfig.toJson()
                )
            )
        }

        private suspend fun seedNotes(dao: NotePresetDao) {
            val defaults = listOf(
                "Leakage rectified" to "Leakage rectified.",
                "Site inspection" to "Site inspection completed.",
                "Excavation" to "Excavation in progress.",
                "Material received" to "Material received.",
                "Before repair" to "Before repair.",
                "After repair" to "After repair."
            )
            defaults.forEach { (name, text) ->
                dao.insert(NotePresetEntity(name = name, noteText = text))
            }
        }
    }
}
