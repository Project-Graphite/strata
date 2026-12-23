package com.projectgraphite.strata.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
data class GoalDetail(val id: String, val taskList: List<Task> = emptyList(), val habits: List<Habit> = emptyList())

@Serializable
data class ActivityItem(val id: String, val kind: String = "", val title: String = "")

@Serializable
data class Activity(val id: String, val verb: String, val actor: Person? = null, val item: ActivityItem? = null, val data: JsonObject = JsonObject(emptyMap()), val createdAt: String = "")
