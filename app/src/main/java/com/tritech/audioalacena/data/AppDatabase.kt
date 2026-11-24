
package com.tritech.audioalacena.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [Producto::class],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun productoDao(): ProductoDao

    companion object {

        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {

                db.execSQL(
                    """
                    CREATE TABLE productos_nueva (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        nombre TEXT NOT NULL,
                        fechaVencimiento INTEGER,
                        cantidad INTEGER NOT NULL,
                        textoOcrCrudo TEXT,
                        requiereRevision INTEGER NOT NULL
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    INSERT INTO productos_nueva (
                        id,
                        nombre,
                        fechaVencimiento,
                        cantidad,
                        textoOcrCrudo,
                        requiereRevision
                    )
                    SELECT
                        id,
                        nombre,
                        fechaVencimiento,
                        cantidad,
                        textoOcrCrudo,
                        requiereRevision
                    FROM productos
                    """.trimIndent()
                )

                db.execSQL("DROP TABLE productos")
                db.execSQL(
                    "ALTER TABLE productos_nueva RENAME TO productos"
                )
            }
        }

        fun getDatabase(context: Context): AppDatabase {

            return INSTANCE ?: synchronized(this) {

                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "audio_alacena_db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()

                INSTANCE = instance
                instance
            }
        }
    }
}
