package vn.nguyennquan.shopeevoucherhub.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.flow.collectLatest
import vn.nguyennquan.shopeevoucherhub.R
import vn.nguyennquan.shopeevoucherhub.ui.calc.CalculatorScreen
import vn.nguyennquan.shopeevoucherhub.ui.common.LocalContainer
import vn.nguyennquan.shopeevoucherhub.ui.detail.DetailScreen
import vn.nguyennquan.shopeevoucherhub.ui.edit.EditScreen
import vn.nguyennquan.shopeevoucherhub.ui.home.HomeScreen
import vn.nguyennquan.shopeevoucherhub.ui.hunt.HuntScreen
import vn.nguyennquan.shopeevoucherhub.ui.importer.ImportScreen
import vn.nguyennquan.shopeevoucherhub.ui.profile.ProfileScreen
import vn.nguyennquan.shopeevoucherhub.ui.sources.SourcesScreen
import vn.nguyennquan.shopeevoucherhub.ui.vouchers.VouchersScreen
import vn.nguyennquan.shopeevoucherhub.ui.wallet.WalletScreen

enum class Tab(val route: String, val label: String, @param:DrawableRes val icon: Int?) {
    HOME("home", "Trang chủ", null),
    VOUCHERS("vouchers", "Voucher", R.drawable.ic_ticket),
    HUNT("hunt", "Săn sale", R.drawable.ic_clock),
    WALLET("wallet", "Ví voucher", R.drawable.ic_wallet),
    PROFILE("profile", "Cá nhân", null);

    @Composable
    fun painter(): Painter = when (this) {
        HOME -> rememberVectorPainter(Icons.Default.Home)
        PROFILE -> rememberVectorPainter(Icons.Default.Person)
        else -> painterResource(icon!!)
    }
}

class HubNav(private val controller: NavHostController) {
    fun back() {
        controller.popBackStack()
    }

    fun tab(tab: Tab) = controller.navigate(tab.route) {
        popUpTo(controller.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }

    fun voucher(id: String) = controller.navigate("voucher/$id") { launchSingleTop = true }
    fun edit(id: String? = null) = controller.navigate(if (id == null) "edit" else "edit?id=$id") { launchSingleTop = true }
    fun import() = controller.navigate("import") { launchSingleTop = true }
    fun calculator() = controller.navigate("calculator") { launchSingleTop = true }
    fun sources() = controller.navigate("sources") { launchSingleTop = true }
}

@Composable
fun HubRoot() {
    val container = LocalContainer.current
    val controller = rememberNavController()
    val nav = remember(controller) { HubNav(controller) }
    val snackbar = remember { SnackbarHostState() }
    val entry by controller.currentBackStackEntryAsState()
    val route = entry?.destination?.route

    LaunchedEffect(Unit) { container.messages.collectLatest { snackbar.showSnackbar(it) } }

    // App mở từ nút Chia sẻ hoặc từ thông báo: phải đợi NavHost dựng xong (route khác null) mới điều hướng được.
    val ready = route != null
    val incoming by container.pendingImport.collectAsStateWithLifecycle()
    LaunchedEffect(incoming, ready) { if (ready && incoming != null) nav.import() }
    val voucherId by container.pendingVoucherId.collectAsStateWithLifecycle()
    LaunchedEffect(voucherId, ready) {
        voucherId?.takeIf { ready }?.let {
            container.pendingVoucherId.value = null
            nav.voucher(it)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (Tab.entries.any { it.route == route }) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    Tab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = tab.route == route,
                            onClick = { nav.tab(tab) },
                            icon = { Icon(tab.painter(), contentDescription = null) },
                            label = { Text(tab.label, maxLines = 1, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        // Mỗi màn hình có thanh tiêu đề tự chừa chỗ cho status bar, nên ở đây chỉ dùng phần đệm phía dưới.
        Box(Modifier.fillMaxSize().padding(bottom = padding.calculateBottomPadding()).consumeWindowInsets(padding.bottomOnly())) {
            NavHost(controller, startDestination = Tab.HOME.route) {
                composable(Tab.HOME.route) { HomeScreen(nav) }
                composable(Tab.VOUCHERS.route) { VouchersScreen(nav) }
                composable(Tab.HUNT.route) { HuntScreen(nav) }
                composable(Tab.WALLET.route) { WalletScreen(nav) }
                composable(Tab.PROFILE.route) { ProfileScreen(nav) }
                composable("voucher/{id}") { DetailScreen(nav, it.arguments?.getString("id").orEmpty()) }
                composable("edit?id={id}", listOf(navArgument("id") { type = NavType.StringType; nullable = true })) {
                    EditScreen(nav, it.arguments?.getString("id"))
                }
                composable("import") { ImportScreen(nav) }
                composable("calculator") { CalculatorScreen(nav) }
                composable("sources") { SourcesScreen(nav) }
            }
        }
    }
}

private fun PaddingValues.bottomOnly() =
    PaddingValues(bottom = calculateBottomPadding())
