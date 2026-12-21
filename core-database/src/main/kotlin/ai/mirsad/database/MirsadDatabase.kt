package ai.mirsad.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration

@Database(
 entities = [TaskEntity::class, TaskStepEntity::class, MemoryEntity::class, SkillEntity::class,
  ProviderEntity::class, LocalModelEntity::class, SecurityEventEntity::class],
 version = 1,
 exportSchema = true,
)
abstract class MirsadDatabase : RoomDatabase() {
 abstract fun tasks(): TaskDao
 abstract fun memories(): MemoryDao
 abstract fun skills(): SkillDao
 abstract fun providers(): ProviderDao
 abstract fun models(): ModelDao
 abstract fun security(): SecurityDao

 companion object {
  /** الترحيلات تُضاف بالتسلسل ولا تُحذف؛ لا يوجد مسح تدميري للبيانات. */
  val MIGRATIONS: Array<Migration> = emptyArray()

  fun open(context: Context): MirsadDatabase =
   Room.databaseBuilder(context.applicationContext, MirsadDatabase::class.java, "mirsad.db")
    .addMigrations(*MIGRATIONS)
    .build()
 }
}
