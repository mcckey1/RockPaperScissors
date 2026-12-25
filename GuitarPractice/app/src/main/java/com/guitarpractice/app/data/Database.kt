package com.guitarpractice.app.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.RoomDatabase
import androidx.room.Transaction
import com.guitarpractice.app.domain.GuitarChoice
import com.guitarpractice.app.domain.Level
import com.guitarpractice.app.domain.Plan
import com.guitarpractice.app.domain.PlanItem
import com.guitarpractice.app.domain.PracticeEntry
import com.guitarpractice.app.domain.Rating
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "practice")
data class PracticeRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val exerciseId: String,
    val epochDay: Long,
    val loggedAtMillis: Long,
    val minutes: Int,
    val bpm: Int?,
    val rating: Rating,
    val note: String,
) {
    fun toDomain() =
        PracticeEntry(id, exerciseId, LocalDate.ofEpochDay(epochDay), loggedAtMillis, minutes, bpm, rating, note)
}

fun PracticeEntry.toRow() =
    PracticeRow(id, exerciseId, day.toEpochDay(), loggedAtMillis, minutes, bpm, rating, note)

@Entity(tableName = "plans")
data class PlanRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startEpochDay: Long,
    val periodDays: Int,
    val guitar: GuitarChoice,
    val level: Level,
    val sessionMinutes: Int,
)

@Entity(
    tableName = "plan_items",
    primaryKeys = ["planId", "position"],
    foreignKeys = [
        ForeignKey(PlanRow::class, parentColumns = ["id"], childColumns = ["planId"], onDelete = ForeignKey.CASCADE),
    ],
)
data class PlanItemRow(val planId: Long, val position: Int, val exerciseId: String, val minutes: Int)

data class PlanWithItems(
    @Embedded val plan: PlanRow,
    @Relation(parentColumn = "id", entityColumn = "planId") val items: List<PlanItemRow>,
) {
    fun toDomain() = Plan(
        id = plan.id,
        start = LocalDate.ofEpochDay(plan.startEpochDay),
        periodDays = plan.periodDays,
        guitar = plan.guitar,
        level = plan.level,
        sessionMinutes = plan.sessionMinutes,
        items = items.sortedBy { it.position }.map { PlanItem(it.exerciseId, it.minutes) },
    )
}

@Dao
abstract class PracticeDao {
    @Query("SELECT * FROM practice ORDER BY loggedAtMillis DESC")
    abstract fun observePractice(): Flow<List<PracticeRow>>

    @Query("SELECT * FROM practice")
    abstract suspend fun allPractice(): List<PracticeRow>

    @Insert
    abstract suspend fun insert(row: PracticeRow): Long

    @Query("DELETE FROM practice WHERE id = :id")
    abstract suspend fun deletePractice(id: Long)

    @Transaction
    @Query("SELECT * FROM plans ORDER BY id DESC LIMIT 1")
    abstract fun observeLatestPlan(): Flow<PlanWithItems?>

    @Transaction
    @Query("SELECT * FROM plans ORDER BY id DESC LIMIT 1")
    abstract suspend fun latestPlan(): PlanWithItems?

    @Insert
    protected abstract suspend fun insertPlan(plan: PlanRow): Long

    @Insert
    protected abstract suspend fun insertItems(items: List<PlanItemRow>)

    @Query("UPDATE plan_items SET exerciseId = :exerciseId WHERE planId = :planId AND position = :position")
    abstract suspend fun replaceItem(planId: Long, position: Int, exerciseId: String)

    @Transaction
    open suspend fun savePlan(plan: Plan): Long {
        val id = insertPlan(
            PlanRow(
                startEpochDay = plan.start.toEpochDay(),
                periodDays = plan.periodDays,
                guitar = plan.guitar,
                level = plan.level,
                sessionMinutes = plan.sessionMinutes,
            ),
        )
        insertItems(plan.items.mapIndexed { i, item -> PlanItemRow(id, i, item.exerciseId, item.minutes) })
        return id
    }
}

@Database(entities = [PracticeRow::class, PlanRow::class, PlanItemRow::class], version = 1)
abstract class AppDatabase : RoomDatabase() {
    abstract fun practice(): PracticeDao
}
