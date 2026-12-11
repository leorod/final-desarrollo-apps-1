package ar.edu.dai.robotmonitor.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "robots")
data class RobotEntity(
    @PrimaryKey val id: String,
    val name: String,
    val sector: String,
    val battery: Int,
    val status: String,
    val updatedAt: Long
)

/**
 * Fila única (id = 1) con el instante de la última sincronización exitosa.
 * Distingue "nunca sincronizado" de "flota vacía confirmada" y se escribe
 * en la misma transacción que el reemplazo de la flota.
 */
@Entity(tableName = "sync_meta")
data class SyncMetaEntity(
    @PrimaryKey val id: Int = 1,
    val lastSuccessAt: Long
)

@Dao
abstract class RobotDao {
    @Query("SELECT * FROM robots ORDER BY id")
    abstract fun observarTodos(): Flow<List<RobotEntity>>

    @Query("SELECT * FROM robots WHERE id = :id")
    abstract suspend fun obtenerPorId(id: String): RobotEntity?

    @Query("SELECT lastSuccessAt FROM sync_meta WHERE id = 1")
    abstract fun observarUltimaSync(): Flow<Long?>

    @Query("DELETE FROM robots")
    protected abstract suspend fun eliminarTodos()

    @Insert(onConflict = OnConflictStrategy.ABORT)
    protected abstract suspend fun insertarTodos(robots: List<RobotEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    protected abstract suspend fun guardarSync(meta: SyncMetaEntity)

    /** Reemplazo atómico: si algo falla, Room revierte y se conserva la flota anterior. */
    @Transaction
    open suspend fun reemplazarFlota(robots: List<RobotEntity>, now: Long) {
        eliminarTodos()
        insertarTodos(robots)
        guardarSync(SyncMetaEntity(lastSuccessAt = now))
    }
}

@Database(entities = [RobotEntity::class, SyncMetaEntity::class], version = 2, exportSchema = false)
abstract class RobotDatabase : RoomDatabase() {
    abstract fun robotDao(): RobotDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `sync_meta` " +
                    "(`id` INTEGER NOT NULL, `lastSuccessAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            }
        }

        @Volatile private var instance: RobotDatabase? = null
        fun get(context: Context): RobotDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext,
                RobotDatabase::class.java, "robots.db")
                .addMigrations(MIGRATION_1_2)
                .build().also { instance = it }
        }
    }
}
