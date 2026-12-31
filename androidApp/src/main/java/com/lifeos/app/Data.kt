package com.lifeos.app

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity
data class Item(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val isNote: Boolean,
    val done: Boolean = false,
    val created: Long = System.currentTimeMillis(),
    val priority: Int = 1,
    val due: Long = -1,
    val project: Long = 0,
    val doing: Boolean = false
)

@Dao
interface ItemDao {
    @Query("SELECT * FROM Item ORDER BY done, created DESC") fun all(): Flow<List<Item>>
    @Insert suspend fun add(item: Item)
    @Update suspend fun update(item: Item)
    @Delete suspend fun delete(item: Item)
}

@Entity
data class Event(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String = "",
    val day: Long,
    val start: Int = 540,
    val end: Int = 600,
    val color: Int = 0,
    val repeat: Int = 0,
    val place: String = "",
    val remind: Int = -1
)

@Dao
interface EventDao {
    @Query("SELECT * FROM Event") fun all(): Flow<List<Event>>
    @Upsert suspend fun save(event: Event): Long
    @Query("SELECT * FROM Event") suspend fun list(): List<Event>
    @Delete suspend fun delete(event: Event)
}

private val addEvents = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `Event` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `day` INTEGER NOT NULL, `start` INTEGER NOT NULL, `end` INTEGER NOT NULL, `color` INTEGER NOT NULL, `repeat` INTEGER NOT NULL, `place` TEXT NOT NULL)")
    }
}

private val addRemind = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `Event` ADD COLUMN `remind` INTEGER NOT NULL DEFAULT -1")
    }
}

@Entity
data class Project(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String, val about: String = "")

@Dao
interface ProjectDao {
    @Query("SELECT * FROM Project ORDER BY name") fun all(): Flow<List<Project>>
    @Upsert suspend fun save(project: Project)
    @Delete suspend fun delete(project: Project)
    @Query("UPDATE Item SET project = 0 WHERE project = :id") suspend fun release(id: Long)
}

private val addProjects = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        listOf("priority INTEGER NOT NULL DEFAULT 1", "due INTEGER NOT NULL DEFAULT -1",
            "project INTEGER NOT NULL DEFAULT 0", "doing INTEGER NOT NULL DEFAULT 0")
            .forEach { db.execSQL("ALTER TABLE Item ADD COLUMN $it") }
        db.execSQL("CREATE TABLE IF NOT EXISTS `Project` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `about` TEXT NOT NULL)")
    }
}

@Database(entities = [Item::class, Event::class, Project::class], version = 4, exportSchema = false)
abstract class Db : RoomDatabase() {
    abstract fun items(): ItemDao
    abstract fun events(): EventDao
    abstract fun projects(): ProjectDao
    companion object {
        @Volatile private var instance: Db? = null
        fun get(context: Context): Db = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, Db::class.java, "lifeos.db")
                .addMigrations(addEvents, addRemind, addProjects).build().also { instance = it }
        }
    }
}
