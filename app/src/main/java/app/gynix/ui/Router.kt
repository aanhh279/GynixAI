package app.gynix.ui

import androidx.compose.runtime.Composable
import app.gynix.AppViewModel

@Composable
fun Router(vm: AppViewModel) {
    val admin = vm.isAdmin
    when (vm.route) {
        "profile" -> ProfileScreen(vm)
        "settings" -> SettingsScreen(vm)
        "notifs" -> NotificationsScreen(vm)
        "apikeys" -> ApiKeysScreen(vm)
        "upgrade" -> UpgradeScreen(vm)
        "coinlog" -> CoinLogScreen(vm)
        "team" -> TeamScreen(vm)
        "security" -> SecurityScreen(vm)
        "codeai" -> CodeWorkspaceScreen(vm)
        "admin" -> if (admin) AdminHome(vm) else ChatScreen(vm)
        "admin/users" -> if (admin) AdminUsers(vm) else ChatScreen(vm)
        "admin/user" -> if (admin) AdminUserDetail(vm) else ChatScreen(vm)
        "admin/chatview" -> if (admin) AdminChatView(vm) else ChatScreen(vm)
        "admin/notifs" -> if (admin) AdminNotifs(vm) else ChatScreen(vm)
        "admin/trial" -> if (admin) AdminTrial(vm) else ChatScreen(vm)
        "admin/aimain" -> if (admin) AdminAiMain(vm) else ChatScreen(vm)
        "admin/models" -> if (admin) AdminModels(vm) else ChatScreen(vm)
        "admin/versions" -> if (admin) AdminVersions(vm) else ChatScreen(vm)
        "admin/prompts" -> if (admin) AdminPrompts(vm) else ChatScreen(vm)
        "admin/provkeys" -> if (admin) AdminProvKeys(vm) else ChatScreen(vm)
        "admin/orders" -> if (admin) AdminOrders(vm) else ChatScreen(vm)
        "admin/coin" -> if (admin) AdminCoin(vm) else ChatScreen(vm)
        "admin/plans" -> if (admin) AdminPlans(vm) else ChatScreen(vm)
        "admin/methods" -> if (admin) AdminMethods(vm) else ChatScreen(vm)
        "admin/dev" -> if (admin) AdminDev(vm) else ChatScreen(vm)
        "admin/teams" -> if (admin) AdminTeams(vm) else ChatScreen(vm)
        "admin/settings" -> if (admin) AdminSettings(vm) else ChatScreen(vm)
        "admin/audit" -> if (admin) AdminAudit(vm) else ChatScreen(vm)
        else -> ChatScreen(vm)
    }
}
