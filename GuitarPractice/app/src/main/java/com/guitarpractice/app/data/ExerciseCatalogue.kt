package com.guitarpractice.app.data

import android.content.Context
import com.guitarpractice.app.domain.Exercise
import kotlinx.serialization.json.Json

/** The built-in library, read from `assets/exercises`, easiest level first. */
class ExerciseCatalogue(val all: List<Exercise>) {
    private val byId = all.associateBy { it.id }

    operator fun get(id: String): Exercise? = byId[id]

    companion object {
        private const val FOLDER = "exercises"

        fun fromAssets(context: Context): ExerciseCatalogue {
            val files = context.assets.list(FOLDER).orEmpty().filter { it.endsWith(".json") }
            return ExerciseCatalogue(
                files.flatMap { file ->
                    parse(context.assets.open("$FOLDER/$file").bufferedReader().use { it.readText() })
                }.sortedBy { it.level },
            )
        }

        fun parse(json: String): List<Exercise> = Json.decodeFromString(json)
    }
}
