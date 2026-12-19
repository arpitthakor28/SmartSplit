package com.example.smartsplit.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.smartsplit.R
import com.example.smartsplit.ui.screens.AccountScreen
import com.example.smartsplit.ui.screens.ActivityScreen
import com.example.smartsplit.ui.screens.AddExpenseScreen
import com.example.smartsplit.ui.screens.ExpenseDetailScreen
import com.example.smartsplit.ui.screens.FriendsScreen
import com.example.smartsplit.ui.screens.GroupDetailScreen
import com.example.smartsplit.ui.screens.GroupsScreen
import com.example.smartsplit.ui.viewmodel.AppEvent
import com.example.smartsplit.ui.viewmodel.AppUiState
import com.example.smartsplit.ui.viewmodel.SmartSplitViewModel

private sealed class BottomRoute(val route: String, val labelRes: Int, val icon: ImageVector) {
    data object Groups : BottomRoute("groups", R.string.nav_groups, Icons.Outlined.Group)
    data object Friends : BottomRoute("friends", R.string.nav_friends, Icons.Outlined.PeopleOutline)
    data object Activity : BottomRoute("activity", R.string.nav_activity, Icons.Outlined.History)
    data object Account : BottomRoute("account", R.string.nav_account, Icons.Outlined.AccountCircle)
}

private val BOTTOM_TABS = listOf(
    BottomRoute.Groups,
    BottomRoute.Friends,
    BottomRoute.Activity,
    BottomRoute.Account
)

@Composable
fun SmartSplitAppRoot(
    state: AppUiState,
    viewModel: SmartSplitViewModel,
    initialInviteCode: String? = null
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val showBottomBar = currentRoute in BOTTOM_TABS.map { it.route }

    val undoLabel = stringResource(R.string.action_undo)
    val deletedFormat = stringResource(R.string.expense_deleted_undo)

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is AppEvent.Toast -> snackbarHostState.showSnackbar(event.message)
                is AppEvent.GroupCreated -> navController.navigate("group/${event.groupId}")
                is AppEvent.ExpenseDeleted -> {
                    val result = snackbarHostState.showSnackbar(
                        message = String.format(deletedFormat, event.title),
                        actionLabel = undoLabel,
                        duration = SnackbarDuration.Long
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        viewModel.undoDeleteExpense(event.expenseId)
                    }
                }
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    BOTTOM_TABS.forEach { tab ->
                        NavigationBarItem(
                            selected = currentRoute == tab.route,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(stringResource(tab.labelRes)) }
                        )
                    }
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = BottomRoute.Groups.route,
            modifier = Modifier.padding(bottom = padding.calculateBottomPadding())
        ) {
            composable(BottomRoute.Groups.route) {
                GroupsScreen(
                    state = state,
                    initialInviteCode = initialInviteCode,
                    onOpenGroup = { groupId -> navController.navigate("group/$groupId") },
                    onCreateGroup = viewModel::createGroup,
                    onJoinByCode = viewModel::joinGroupByInviteCode
                )
            }
            composable(BottomRoute.Friends.route) {
                FriendsScreen(
                    state = state,
                    onAddFriend = viewModel::addFriend,
                    onDeleteFriend = viewModel::deleteFriend,
                    onMessage = viewModel::emitToast
                )
            }
            composable(BottomRoute.Activity.route) {
                ActivityScreen(
                    state = state,
                    onUndoDeleteExpense = viewModel::undoDeleteExpense
                )
            }
            composable(BottomRoute.Account.route) {
                AccountScreen(
                    state = state,
                    onSaveProfile = viewModel::saveProfile,
                    onSyncNow = viewModel::triggerSyncNow,
                    onClearAllData = viewModel::clearAllLocalData
                )
            }
            composable(
                route = "group/{groupId}",
                arguments = listOf(navArgument("groupId") { type = NavType.StringType })
            ) { entry ->
                val groupId = entry.arguments?.getString("groupId") ?: return@composable
                GroupDetailScreen(
                    groupId = groupId,
                    state = state,
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onAddExpense = { id, fromPool -> navController.navigate("addExpense/$id?fromPool=$fromPool") },
                    onOpenExpense = { expenseId -> navController.navigate("expense/$expenseId") },
                    onGroupDeleted = { navController.popBackStack() },
                    onMessage = viewModel::emitToast
                )
            }
            composable(
                route = "expense/{expenseId}",
                arguments = listOf(navArgument("expenseId") { type = NavType.StringType })
            ) { entry ->
                val expenseId = entry.arguments?.getString("expenseId") ?: return@composable
                ExpenseDetailScreen(
                    expenseId = expenseId,
                    state = state,
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() }
                )
            }
            composable(
                route = "addExpense/{groupId}?fromPool={fromPool}",
                arguments = listOf(
                    navArgument("groupId") { type = NavType.StringType },
                    navArgument("fromPool") {
                        type = NavType.BoolType
                        defaultValue = false
                    }
                )
            ) { entry ->
                val groupId = entry.arguments?.getString("groupId") ?: return@composable
                val fromPool = entry.arguments?.getBoolean("fromPool") ?: false
                AddExpenseScreen(
                    groupId = groupId,
                    initialPayFromPool = fromPool,
                    state = state,
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onSaved = { navController.popBackStack() }
                )
            }
        }
    }
}
