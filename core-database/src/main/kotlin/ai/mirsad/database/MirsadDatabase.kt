package ai.mirsad.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration

@Database(
 entities = [TaskEntity::class, TaskStepEntity::class, MemoryEntity::class, SkillEntity::class,
  ProviderEntity::class, LocalModelEntity::class, SecurityEventEntity::class],
 version = 2,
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
  val MIGRATION_1_2 = object : Migration(1, 2) {
   override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
    db.execSQL("ALTER TABLE providers ADD COLUMN sealedKeys TEXT")
   }
  }
  val MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2)

  fun open(context: Context): MirsadDatabase =
   Room.databaseBuilder(context.applicationContext, MirsadDatabase::class.java, "mirsad.db")
    .addMigrations(*MIGRATIONS)
    .build()
 }
}
