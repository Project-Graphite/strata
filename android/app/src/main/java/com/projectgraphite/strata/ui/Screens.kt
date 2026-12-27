package com.projectgraphite.strata.ui

import androidx.compose.runtime.Composable
import com.projectgraphite.strata.ui.library.BoardScreen
import com.projectgraphite.strata.ui.library.BoardsScreen
import com.projectgraphite.strata.ui.library.BookmarksScreen
import com.projectgraphite.strata.ui.library.FilesScreen
import com.projectgraphite.strata.ui.library.GoalsScreen
import com.projectgraphite.strata.ui.library.HabitsScreen
import com.projectgraphite.strata.ui.library.JournalScreen
import com.projectgraphite.strata.ui.library.PageScreen
import com.projectgraphite.strata.ui.library.PagesScreen
import com.projectgraphite.strata.ui.library.PeopleScreen
import com.projectgraphite.strata.ui.library.PersonScreen
import com.projectgraphite.strata.ui.library.QuickNotesScreen
import com.projectgraphite.strata.ui.library.RecipeScreen
import com.projectgraphite.strata.ui.library.RecipesScreen
import com.projectgraphite.strata.ui.library.SpaceScreen
import com.projectgraphite.strata.ui.money.AccountScreen
import com.projectgraphite.strata.ui.money.AccountsScreen
import com.projectgraphite.strata.ui.money.BudgetsScreen
import com.projectgraphite.strata.ui.money.CapturesScreen
import com.projectgraphite.strata.ui.money.InsightsScreen
import com.projectgraphite.strata.ui.money.RecurringScreen
import com.projectgraphite.strata.ui.money.SubscriptionScreen
import com.projectgraphite.strata.ui.money.TransactionScreen
import com.projectgraphite.strata.ui.money.TransactionsScreen
import com.projectgraphite.strata.ui.plan.CalendarEventScreen
import com.projectgraphite.strata.ui.plan.EventScreen
import com.projectgraphite.strata.ui.plan.TaskScreen
import com.projectgraphite.strata.ui.settings.AboutScreen
import com.projectgraphite.strata.ui.settings.DevicesScreen
import com.projectgraphite.strata.ui.settings.NotificationsScreen
import com.projectgraphite.strata.ui.settings.PhoneCaptureScreen
import com.projectgraphite.strata.ui.settings.SettingsScreen
import com.projectgraphite.strata.ui.settings.TrashScreen

@Composable
fun Screen(route: Route) = when (route) {
    is Route.Task -> TaskScreen(route.id)
    is Route.Event -> EventScreen(route.id)
    is Route.CalendarEvent -> CalendarEventScreen(route.entry)
    is Route.Transaction -> TransactionScreen(route.id)
    is Route.Transactions -> TransactionsScreen(route.query, route.title)
    is Route.Account -> AccountScreen(route.id)
    Route.Accounts, Route.Wealth -> AccountsScreen()
    Route.Recurring -> RecurringScreen()
    is Route.Subscription -> SubscriptionScreen(route.id)
    Route.Insights -> InsightsScreen()
    Route.Budgets -> BudgetsScreen()
    Route.Captures -> CapturesScreen()
    Route.PhoneCapture -> PhoneCaptureScreen()
    is Route.Note -> PageScreen(route.id)
    is Route.Board -> BoardScreen(route.id)
    is Route.Pages -> PagesScreen(route.parentId, route.title)
    Route.QuickNotes -> QuickNotesScreen()
    Route.Boards -> BoardsScreen()
    Route.Bookmarks -> BookmarksScreen()
    is Route.Files -> FilesScreen(route.query, route.title)
    is Route.Journal -> JournalScreen(route.day)
    Route.Goals -> GoalsScreen()
    Route.Habits -> HabitsScreen()
    Route.People -> PeopleScreen()
    is Route.Person -> PersonScreen(route.id)
    Route.Recipes -> RecipesScreen()
    is Route.Recipe -> RecipeScreen(route.id)
    is Route.Space -> SpaceScreen(route.id)
    Route.Inbox -> InboxScreen()
    Route.Search -> SearchScreen()
    Route.Settings -> SettingsScreen()
    Route.Notifications -> NotificationsScreen()
    Route.Devices -> DevicesScreen()
    Route.Trash -> TrashScreen()
    Route.About -> AboutScreen()
}
