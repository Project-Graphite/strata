package com.projectgraphite.strata.model

import com.projectgraphite.strata.core.Resource
import kotlinx.serialization.builtins.ListSerializer

object LibraryResources {
    val finishedGoals = Resource("/me/goals?status=finished", ListSerializer(Goal.serializer()), setOf("items", "tasks"))

    fun goal(id: String) = Resource("/goals/$id", GoalDetail.serializer(), setOf("items", "tasks", "habits"), daily = true)

    fun activity(spaceId: String) = Resource("/spaces/$spaceId/activity?page=1", Page.serializer(Activity.serializer()), setOf("items", "tasks", "spaces", "tags"))

    fun journal(year: Int) = Resource("/me/journal?year=$year", JournalYear.serializer(), setOf("journal"), daily = true)
}
