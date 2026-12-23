package com.projectgraphite.strata.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.projectgraphite.strata.core
import com.projectgraphite.strata.core.Days
import com.projectgraphite.strata.core.fields
import com.projectgraphite.strata.core.json
import com.projectgraphite.strata.core.localId
import com.projectgraphite.strata.core.scaled
import com.projectgraphite.strata.core.text
import com.projectgraphite.strata.model.Meal
import com.projectgraphite.strata.model.Recipe
import com.projectgraphite.strata.model.Resources
import com.projectgraphite.strata.model.planMeal
import com.projectgraphite.strata.model.removeMeal
import com.projectgraphite.strata.model.saveRecipe
import com.projectgraphite.strata.model.trash
import com.projectgraphite.strata.ui.Detail
import com.projectgraphite.strata.ui.LocalNavigator
import com.projectgraphite.strata.ui.Route
import com.projectgraphite.strata.ui.browse
import com.projectgraphite.strata.ui.data
import com.projectgraphite.strata.ui.design.Badge
import com.projectgraphite.strata.ui.design.CheckCircle
import com.projectgraphite.strata.ui.design.Choice
import com.projectgraphite.strata.ui.design.ChoiceSheet
import com.projectgraphite.strata.ui.design.Empty
import com.projectgraphite.strata.ui.design.Field
import com.projectgraphite.strata.ui.design.FormSheet
import com.projectgraphite.strata.ui.design.Gutter
import com.projectgraphite.strata.ui.design.Heading
import com.projectgraphite.strata.ui.design.IconAction
import com.projectgraphite.strata.ui.design.Icons
import com.projectgraphite.strata.ui.design.Line
import com.projectgraphite.strata.ui.design.MenuItem
import com.projectgraphite.strata.ui.design.MenuSheet
import com.projectgraphite.strata.ui.design.Panel
import com.projectgraphite.strata.ui.design.QuietButton
import com.projectgraphite.strata.ui.design.Segments
import com.projectgraphite.strata.ui.design.Switch
import com.projectgraphite.strata.ui.design.TextAction
import com.projectgraphite.strata.ui.design.Tone
import com.projectgraphite.strata.ui.design.Type
import com.projectgraphite.strata.ui.design.Words
import com.projectgraphite.strata.ui.design.panelItems
import com.projectgraphite.strata.ui.loaded
import com.projectgraphite.strata.ui.sentence
import com.projectgraphite.strata.ui.watch
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

private val meals = listOf("breakfast", "lunch", "dinner")

private fun time(minutes: Int): String = listOfNotNull((minutes / 60).takeIf { it > 0 }?.let { "$it h" }, (minutes % 60).takeIf { it > 0 }?.let { "$it min" }).joinToString(" ")

private fun Recipe.facts(): String = listOfNotNull(((prepMinutes ?: 0) + (cookMinutes ?: 0)).takeIf { it > 0 }?.let(::time), servings?.let { "serves $it" }).joinToString(" · ").sentence()

@Composable
fun RecipesScreen() {
    val navigator = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val view by watch(Resources.recipes)
    var planning by rememberSaveable { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Recipe?>(null) }
    var week by rememberSaveable { mutableStateOf(Days.today().with(TemporalAdjusters.previousOrSame(Days.weekStart)).toString()) }
    val from = LocalDate.parse(week)
    val planned = data(Resources.meals(week)).orEmpty()
    var choosing by remember { mutableStateOf<LocalDate?>(null) }
    var removing by remember { mutableStateOf<Meal?>(null) }
    Detail("Recipes", { IconAction(Icons.plus, "Add a recipe", { adding = true }) }) {
        item("filter") { Segments(listOf(false to "Recipes", true to "Meal plan"), planning, { planning = it }, Modifier.padding(bottom = 12.dp)) }
        if (planning) {
            item("week") {
                Row(Modifier.fillMaxWidth().padding(start = Gutter + 4.dp, end = 6.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Words(Days.span(from, from.plusDays(6)), Type.strong, Modifier.weight(1f), lines = 1)
                    IconAction(Icons.before, "Week before", { week = from.minusWeeks(1).toString() })
                    IconAction(Icons.chevron, "Week after", { week = from.plusWeeks(1).toString() })
                }
            }
            items((0L..6L).map(from::plusDays), LocalDate::toString) { day ->
                Panel(Modifier.padding(bottom = 8.dp), PaddingValues(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Words(Days.full(day), Type.label, Modifier.weight(1f), color = if (day == Days.today()) Tone.ink else Tone.muted, lines = 1)
                        IconAction(Icons.plus, "Plan a meal on ${Days.full(day)}", { choosing = day }, tint = Tone.muted)
                    }
                    planned.filter { it.day == day.toString() }.sortedBy { meals.indexOf(it.meal) }.forEach { meal ->
                        Row(Modifier.fillMaxWidth().clickable { meal.recipe?.let { navigator.open(Route.Recipe(it.id)) } ?: run { removing = meal } }.heightIn(min = 46.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Words(meal.meal.sentence(), Type.small, Modifier.width(70.dp), lines = 1)
                            Words(meal.recipe?.title ?: meal.note, Type.body, Modifier.weight(1f), lines = 2)
                            IconAction(Icons.close, "Remove ${meal.recipe?.title ?: meal.note}", { removing = meal }, tint = Tone.muted)
                        }
                    }
                }
            }
            if (planned.any { it.recipe != null }) item("shopping") {
                QuietButton("Make a shopping list", {
                    scope.launch {
                        online("Making a shopping list") {
                            val made = json.parseToJsonElement(core.api.send("POST", "/me/meal-plan/shopping-list", fields("from" to week).toString()).body)
                            core.store.say("${made.text("added")} added to Shopping" + if (made.text("already") == "0") "" else ", ${made.text("already")} already there")
                        }
                    }
                }, Modifier.fillMaxWidth().padding(horizontal = Gutter), icon = Icons.checklist)
            }
        } else {
            loaded(view) { recipes ->
                if (recipes.isEmpty()) item("empty") { Empty(Icons.recipe, "No recipes yet", "Bring one in from a web page, or write your own.", action = "Add a recipe") { adding = true } }
                panelItems(recipes.sortedBy { it.title.lowercase() }, Recipe::id) { recipe -> Line(recipe.title, subtitle = recipe.facts(), leading = { Badge(Icons.recipe, Tone.of("orange")) }) { navigator.open(Route.Recipe(recipe.id)) } }
            }
        }
    }
    if (adding) MenuSheet(listOf(MenuItem("From a web page", Icons.link) { importing = true }, MenuItem("Write it yourself", Icons.text) { editing = Recipe(localId(), "") }), { adding = false }, "Add a recipe")
    if (importing) NameSheet("From a web page", "Web address", "Read the recipe", { importing = false }, keyboard = KeyboardType.Uri) { typed ->
        val url = if ("://" in typed) typed else "https://$typed"
        scope.launch {
            core.store.say("Reading the page")
            online("Reading a recipe") { editing = json.decodeFromString(Recipe.serializer(), JsonObject(json.parseToJsonElement(core.api.send("POST", "/recipes/import", fields("url" to url).toString()).body).jsonObject + fields("id" to localId(), "sourceUrl" to url)).toString()) }
        }
    }
    editing?.let { RecipeForm(it, isNew = true) { editing = null } }
    choosing?.let { day -> MealForm(day, view.data.orEmpty(), { choosing = null }) { meal, recipe, note -> core.act.planMeal(day, meal, recipe, note, from) } }
    removing?.let { meal -> MenuSheet(listOf(MenuItem("Take it off the plan", Icons.close, danger = true) { core.act.removeMeal(meal, from) }), { removing = null }, meal.recipe?.title ?: meal.note) }
}

@Composable
private fun MealForm(day: LocalDate, recipes: List<Recipe>, onClose: () -> Unit, onDone: (String, Recipe?, String) -> Unit) {
    var meal by rememberSaveable { mutableStateOf("dinner") }
    var note by rememberSaveable { mutableStateOf("") }
    FormSheet(Days.full(day), "Add", onClose, note.isNotBlank(), onSubmit = {
        onDone(meal, null, note.trim())
        onClose()
    }) {
        Segments(meals.map { it to it.sentence() }, meal, { meal = it })
        Field(note, { note = it.take(200) }, "What are you having?", placeholder = "Leftovers, eating out", keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
        val found = recipes.filter { it.title.contains(note.trim(), ignoreCase = true) }
        if (found.isNotEmpty()) Column {
            Words("Your recipes", Type.label, Modifier.padding(bottom = 2.dp))
            found.sortedBy { it.title.lowercase() }.forEach { recipe ->
                TextAction(recipe.title, {
                    onDone(meal, recipe, "")
                    onClose()
                })
            }
        }
    }
}

@Composable
fun RecipeScreen(id: String) {
    val navigator = LocalNavigator.current
    val context = LocalContext.current
    val screen = LocalView.current
    val view by watch(Resources.recipes)
    val recipe = view.data?.find { it.id == id || it.id == core.store.resolve(id) }
    var servings by rememberSaveable(recipe?.servings) { mutableIntStateOf(recipe?.servings ?: 1) }
    var ticked by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var awake by rememberSaveable { mutableStateOf(true) }
    var menu by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var planning by remember { mutableStateOf(false) }
    var day by remember { mutableStateOf<LocalDate?>(null) }
    fun tick(key: String) { ticked = if (key in ticked) ticked - key else ticked + key }
    DisposableEffect(awake) {
        screen.keepScreenOn = awake
        onDispose { screen.keepScreenOn = false }
    }
    Detail("", { if (recipe != null) IconAction(Icons.more, "More", { menu = true }) }) {
        if (recipe == null) {
            if (view.data == null) loaded(view) {} else item("gone") { Empty(Icons.recipe, "This recipe is not here", "It may be in the trash.") }
            return@Detail
        }
        item("head") {
            Column(Modifier.padding(horizontal = Gutter + 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Words(recipe.title, Type.title)
                listOfNotNull(recipe.prepMinutes?.takeIf { it > 0 }?.let { "${time(it)} to prepare" }, recipe.cookMinutes?.takeIf { it > 0 }?.let { "${time(it)} to cook" }).joinToString(" · ").takeIf(String::isNotEmpty)?.let { Words(it, Type.small) }
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Words("Keep the screen on", Type.body, Modifier.weight(1f), color = Tone.soft)
                    Switch(awake, { awake = it }, "Keep the screen on")
                }
            }
        }
        if (recipe.ingredients.isNotEmpty()) {
            item("ingredients-heading") {
                Row(Modifier.fillMaxWidth().padding(end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Heading("Ingredients", Modifier.weight(1f))
                    if (recipe.servings != null) {
                        IconAction(Icons.before, "Fewer servings", { servings-- }, enabled = servings > 1)
                        Words("Serves $servings", Type.label, color = if (servings == recipe.servings) Tone.muted else Tone.ink, lines = 1)
                        IconAction(Icons.chevron, "More servings", { servings++ }, enabled = servings < 100)
                    }
                }
            }
            panelItems(recipe.ingredients.withIndex().toList(), { "ingredient-${it.index}" }) { (index, line) ->
                val done = "i$index" in ticked
                val text = scaled(line, servings.toDouble() / (recipe.servings ?: servings))
                Row(Modifier.fillMaxWidth().clickable(role = Role.Checkbox) { tick("i$index") }.padding(start = 12.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    CheckCircle(done, text, { tick("i$index") })
                    Words(text, if (done) Type.body.copy(textDecoration = TextDecoration.LineThrough) else Type.body, Modifier.padding(vertical = 11.dp), color = if (done) Tone.muted else Tone.ink)
                }
            }
        }
        if (recipe.steps.isNotEmpty()) {
            item("steps-heading") { Heading("Steps") }
            panelItems(recipe.steps.withIndex().toList(), { "step-${it.index}" }) { (index, step) ->
                val done = "s$index" in ticked
                Row(Modifier.fillMaxWidth().clickable(role = Role.Checkbox, onClickLabel = if (done) "Mark as not done" else "Mark as done") { tick("s$index") }.padding(horizontal = 16.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Words("${index + 1}", Type.heading, Modifier.width(24.dp), color = if (done) Tone.faint else Tone.of("orange"))
                    Words(step, Type.body, Modifier.weight(1f), color = if (done) Tone.faint else Tone.ink)
                }
            }
        }
        recipe.sourceUrl?.let { url -> item("source") { TextAction("From ${url.substringAfter("://").removePrefix("www.").substringBefore('/')}", { context.browse(url) }, Modifier.padding(horizontal = Gutter - 4.dp, vertical = 8.dp), color = Tone.muted) } }
    }
    if (recipe == null) return
    if (menu) {
        MenuSheet(
            listOf(
                MenuItem("Put it on the meal plan", Icons.calendar) { planning = true },
                MenuItem("Edit", Icons.text) { editing = true },
                MenuItem("Move to the trash", Icons.trash, danger = true) {
                    core.act.trash(recipe)
                    navigator.back()
                },
            ),
            { menu = false },
        )
    }
    if (editing) RecipeForm(recipe, isNew = false) { editing = false }
    if (planning) ChoiceSheet("Which day?", (0L..6L).map(Days.today()::plusDays).map { Choice(it, Days.full(it), if (it == Days.today()) "Today" else null) }, null, { planning = false }) { day = it }
    day?.let { date ->
        ChoiceSheet("Which meal?", meals.map { Choice(it, it.sentence()) }, null, { day = null }) { meal ->
            core.act.planMeal(date, meal, recipe, "", date.with(TemporalAdjusters.previousOrSame(Days.weekStart)))
            core.store.say("${recipe.title} is planned for ${Days.label(date).let { if (it == "Today" || it == "Tomorrow") it.lowercase() else it }}")
        }
    }
}

@Composable
private fun RecipeForm(recipe: Recipe, isNew: Boolean, onClose: () -> Unit) {
    val sentences = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
    val digits = KeyboardOptions(keyboardType = KeyboardType.Number)
    var title by rememberSaveable { mutableStateOf(recipe.title) }
    var servings by rememberSaveable { mutableStateOf(recipe.servings?.toString().orEmpty()) }
    var prep by rememberSaveable { mutableStateOf(recipe.prepMinutes?.toString().orEmpty()) }
    var cook by rememberSaveable { mutableStateOf(recipe.cookMinutes?.toString().orEmpty()) }
    var ingredients by rememberSaveable { mutableStateOf(recipe.ingredients.joinToString("\n")) }
    var steps by rememberSaveable { mutableStateOf(recipe.steps.joinToString("\n")) }
    fun lines(text: String) = text.lines().map(String::trim).filter(String::isNotEmpty)
    FormSheet(if (isNew) "New recipe" else "Edit recipe", "Save", onClose, title.isNotBlank(), onSubmit = {
        core.act.saveRecipe(recipe.copy(title = title.trim(), servings = servings.toIntOrNull()?.coerceIn(1, 100), prepMinutes = prep.toIntOrNull()?.takeIf { it > 0 }, cookMinutes = cook.toIntOrNull()?.takeIf { it > 0 }, ingredients = lines(ingredients), steps = lines(steps)), isNew)
        onClose()
    }) {
        Field(title, { title = it.take(200) }, "Name", keyboard = sentences)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field(servings, { servings = it.filter(Char::isDigit).take(3) }, "Serves", Modifier.weight(1f), keyboard = digits)
            Field(prep, { prep = it.filter(Char::isDigit).take(4) }, "Prepare, min", Modifier.weight(1f), keyboard = digits)
            Field(cook, { cook = it.filter(Char::isDigit).take(4) }, "Cook, min", Modifier.weight(1f), keyboard = digits)
        }
        Field(ingredients, { ingredients = it }, "Ingredients, one on each line", single = false, minLines = 4, keyboard = sentences)
        Field(steps, { steps = it }, "Steps, one on each line", single = false, minLines = 4, keyboard = sentences)
    }
}
