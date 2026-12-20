package com.ddi.platform.feature.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.ddi.platform.R
import com.ddi.platform.core.domain.Capability
import com.ddi.platform.feature.AppViewModel
import com.ddi.platform.core.domain.DemoData
import com.ddi.platform.feature.customer.CartScreen
import com.ddi.platform.feature.customer.CheckoutScreen
import com.ddi.platform.feature.customer.CustomerHomeScreen
import com.ddi.platform.feature.customer.CustomerOrdersScreen
import com.ddi.platform.feature.customer.DiscoveryScreen
import com.ddi.platform.feature.customer.ProductDetailScreen
import com.ddi.platform.feature.customer.SupportCaseScreen
import com.ddi.platform.feature.customer.CustomerPlaceholderScreen
import com.ddi.platform.feature.customer.CustomerPlaceholders
import com.ddi.platform.feature.driver.AssignmentDetailScreen
import com.ddi.platform.feature.driver.DriverHomeScreen
import com.ddi.platform.feature.driver.DriverPlaceholderScreen
import com.ddi.platform.feature.driver.DriverPlaceholders
import com.ddi.platform.feature.driver.JobsScreen
import com.ddi.platform.feature.driver.EarningsScreen
import com.ddi.platform.feature.driver.OfflineQueueScreen
import com.ddi.platform.feature.driver.SafetyScreen
import com.ddi.platform.feature.driver.VehicleInspectionScreen
import com.ddi.platform.feature.driver.PickupScreen
import com.ddi.platform.feature.driver.PodScreen
import com.ddi.platform.feature.owner.CatalogScreen
import com.ddi.platform.feature.owner.InventoryScreen
import com.ddi.platform.feature.owner.MerchantOrdersScreen
import com.ddi.platform.feature.owner.OwnerDispatchScreen
import com.ddi.platform.feature.owner.OwnerPlaceholderScreen
import com.ddi.platform.feature.owner.OwnerPlaceholders
import com.ddi.platform.feature.platform.PlatformOwnerScreen
import com.ddi.platform.feature.settings.LanguageSettingsScreen
import com.ddi.platform.feature.workspace.WorkspaceScreen

/**
 * Navigation (§31.3): workspace resolver first, then capability-gated module
 * graphs in one host. Bottom bar shows only the active capability's tabs.
 *
 * Deep links (/jobs/{id}, /assignments/{id}/offer, /shipments/{id},
 * /documents/{id}) map onto these routes; verified App Links are declared
 * once the production host exists, and every link re-authorizes server-side.
 * The job-execution flow (detail → pickup → POD) is linear and survives
 * process death via Room + saved state (§31.3/§31.4).
 */
object Routes {
    const val WORKSPACE = "workspace"
    const val DRIVER_HOME = "driver/home"          // DR-001
    const val DRIVER_JOBS = "driver/jobs"          // DR-004
    const val DRIVER_QUEUE = "driver/queue"        // DR-013
    const val ASSIGNMENT = "driver/assignments/{assignmentId}" // DR-005
    const val PICKUP = "driver/jobs/{deliveryJobId}/pickup"    // DR-007
    const val POD = "driver/jobs/{deliveryJobId}/pod"          // DR-009
    const val CUSTOMER_HOME = "customer/home"      // CU-001 + CU-005
    const val OWNER_DISPATCH = "owner/dispatch"    // SO-008
    const val PLATFORM_CONSOLE = "platform/console" // PA companion
    // v1.2 Part III routes
    const val DRIVER_EARNINGS = "driver/earnings"       // Sec. 41.1
    const val DRIVER_INSPECTION = "driver/inspection"   // Sec. 41.1
    const val DRIVER_SAFETY = "driver/safety"           // Sec. 41.6
    const val CUSTOMER_SHOP = "customer/shop"           // Sec. 43 discovery
    const val CUSTOMER_PRODUCT = "customer/product/{itemId}"
    const val CUSTOMER_CART = "customer/cart"           // Sec. 43.3
    const val CUSTOMER_CHECKOUT = "customer/checkout"   // Sec. 43.6
    const val CUSTOMER_ORDERS = "customer/orders"       // Sec. 43.1
    const val CUSTOMER_SUPPORT = "customer/support"     // Sec. 43.4
    const val OWNER_CATALOG = "owner/catalog"           // Sec. 42.1
    const val OWNER_INVENTORY = "owner/inventory"       // Sec. 42.6
    const val OWNER_ORDERS = "owner/orders"             // Sec. 42.3
    const val SETTINGS_LANGUAGE = "settings/language"   // Sec. 39.3

    fun product(itemId: String) = "customer/product/$itemId"

    fun assignment(id: String) = "driver/assignments/$id"
    fun pickup(deliveryJobId: String) = "driver/jobs/$deliveryJobId/pickup"
    fun pod(deliveryJobId: String) = "driver/jobs/$deliveryJobId/pod"
    fun placeholder(specId: String) = "placeholder/$specId"
}

private data class Tab(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector,
)

private fun tabsFor(capability: Capability): List<Tab> = when (capability) {
    Capability.DRIVER -> listOf(
        Tab(Routes.DRIVER_HOME, R.string.nav_home, Icons.Filled.Home),
        Tab(Routes.DRIVER_JOBS, R.string.nav_jobs, Icons.AutoMirrored.Filled.List),
        Tab(Routes.DRIVER_EARNINGS, R.string.nav_earnings, Icons.Filled.Info),
        Tab(Routes.DRIVER_QUEUE, R.string.nav_queue, Icons.Filled.Info),
        Tab(Routes.SETTINGS_LANGUAGE, R.string.nav_language, Icons.Filled.Settings),
    )
    Capability.CUSTOMER -> listOf(
        Tab(Routes.CUSTOMER_HOME, R.string.nav_home, Icons.Filled.Home),
        Tab(Routes.CUSTOMER_SHOP, R.string.nav_shop, Icons.AutoMirrored.Filled.List),
        Tab(Routes.CUSTOMER_CART, R.string.nav_cart, Icons.Filled.Info),
        Tab(Routes.CUSTOMER_ORDERS, R.string.nav_orders, Icons.AutoMirrored.Filled.List),
        Tab(Routes.SETTINGS_LANGUAGE, R.string.nav_language, Icons.Filled.Settings),
    )
    Capability.SERVICES_OWNER -> listOf(
        Tab(Routes.OWNER_DISPATCH, R.string.nav_dispatch, Icons.AutoMirrored.Filled.List),
        Tab(Routes.OWNER_CATALOG, R.string.nav_catalog, Icons.Filled.Home),
        Tab(Routes.OWNER_ORDERS, R.string.nav_orders, Icons.AutoMirrored.Filled.List),
        Tab(Routes.DRIVER_QUEUE, R.string.nav_queue, Icons.Filled.Info),
        Tab(Routes.SETTINGS_LANGUAGE, R.string.nav_language, Icons.Filled.Settings),
    )
    Capability.PLATFORM_OWNER -> listOf(
        Tab(Routes.PLATFORM_CONSOLE, R.string.nav_console, Icons.Filled.Settings),
        Tab(Routes.DRIVER_QUEUE, R.string.nav_queue, Icons.Filled.Info),
        Tab(Routes.SETTINGS_LANGUAGE, R.string.nav_language, Icons.Filled.Settings),
    )
}

private fun homeRouteFor(capability: Capability): String = when (capability) {
    Capability.DRIVER -> Routes.DRIVER_HOME
    Capability.CUSTOMER -> Routes.CUSTOMER_HOME
    Capability.SERVICES_OWNER -> Routes.OWNER_DISPATCH
    Capability.PLATFORM_OWNER -> Routes.PLATFORM_CONSOLE
}

@Composable
fun DdiNavHost(
    viewModel: AppViewModel,
    navController: NavHostController = rememberNavController(),
) {
    val capability by viewModel.capability.collectAsState()
    val availability by viewModel.availability.collectAsState()
    val assignments by viewModel.assignments.collectAsState()
    val pendingOperations by viewModel.pendingOperations.collectAsState()
    val pendingCount by viewModel.pendingCount.collectAsState()
    val conflictCount by viewModel.conflictCount.collectAsState()
    val queuedNoticeVisible by viewModel.queuedNoticeVisible.collectAsState()
    val cartQuantities by viewModel.cartQuantities.collectAsState()
    val languageCode by viewModel.languageCode.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    val queuedMessage = stringResource(R.string.queued_notice)
    LaunchedEffect(queuedNoticeVisible) {
        if (queuedNoticeVisible) {
            snackbarHostState.showSnackbar(queuedMessage)
            viewModel.dismissQueuedNotice()
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val tabs = tabsFor(capability)
    val showBottomBar = currentRoute != Routes.WORKSPACE &&
        tabs.any { it.route == currentRoute }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    tabs.forEach { tab ->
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
                            icon = {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = stringResource(tab.labelRes),
                                )
                            },
                            label = { Text(stringResource(tab.labelRes)) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.WORKSPACE,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(Routes.WORKSPACE) {
                WorkspaceScreen(
                    selected = capability,
                    onSelect = viewModel::selectCapability,
                    onContinue = {
                        navController.navigate(homeRouteFor(capability)) {
                            popUpTo(Routes.WORKSPACE) { inclusive = true }
                        }
                    },
                )
            }

            // ---- Driver module (DR-001…DR-013) ----
            composable(Routes.DRIVER_HOME) {
                DriverHomeScreen(
                    availability = availability,
                    assignments = assignments,
                    pendingCount = pendingCount,
                    onSetAvailability = viewModel::setAvailability,
                    onOpenJobs = { navController.navigate(Routes.DRIVER_JOBS) },
                    onOpenQueue = { navController.navigate(Routes.DRIVER_QUEUE) },
                    onOpenEarnings = { navController.navigate(Routes.DRIVER_EARNINGS) },
                    onOpenInspection = { navController.navigate(Routes.DRIVER_INSPECTION) },
                    onOpenSafety = { navController.navigate(Routes.DRIVER_SAFETY) },
                )
            }
            composable(Routes.DRIVER_JOBS) {
                JobsScreen(
                    assignments = assignments,
                    onOpenAssignment = { navController.navigate(Routes.assignment(it)) },
                )
            }
            composable(
                route = Routes.ASSIGNMENT,
                arguments = listOf(navArgument("assignmentId") { type = NavType.StringType }),
            ) { entry ->
                val assignmentId = entry.arguments?.getString("assignmentId").orEmpty()
                AssignmentDetailScreen(
                    assignment = assignments.firstOrNull { it.id == assignmentId },
                    onAccept = { viewModel.decideAssignment(it, accept = true) },
                    onReject = { viewModel.decideAssignment(it, accept = false) },
                    onOpenPickup = { navController.navigate(Routes.pickup(it)) },
                    onOpenPod = { navController.navigate(Routes.pod(it)) },
                )
            }
            composable(
                route = Routes.PICKUP,
                arguments = listOf(navArgument("deliveryJobId") { type = NavType.StringType }),
            ) { entry ->
                val jobId = entry.arguments?.getString("deliveryJobId").orEmpty()
                PickupScreen(
                    deliveryJobId = jobId,
                    onConfirm = { id, count, condition ->
                        viewModel.confirmPickup(id, count, condition)
                        navController.popBackStack()
                    },
                )
            }
            composable(
                route = Routes.POD,
                arguments = listOf(navArgument("deliveryJobId") { type = NavType.StringType }),
            ) { entry ->
                val jobId = entry.arguments?.getString("deliveryJobId").orEmpty()
                PodScreen(
                    deliveryJobId = jobId,
                    onSubmit = { id, name, otp, notes ->
                        viewModel.submitProofOfDelivery(id, name, otp, notes)
                        navController.popBackStack()
                    },
                )
            }
            composable(Routes.DRIVER_QUEUE) {
                OfflineQueueScreen(
                    operations = pendingOperations,
                    onSyncNow = viewModel::syncNow,
                )
            }

            // ---- Customer module (CU-001…CU-013) ----
            composable(Routes.CUSTOMER_HOME) {
                CustomerHomeScreen(
                    pendingCount = pendingCount,
                    onSubmitCargoRequest = viewModel::submitCargoRequest,
                )
            }

            // ---- Services Owner companion (SO-008) ----
            composable(Routes.OWNER_DISPATCH) {
                OwnerDispatchScreen(
                    assignments = assignments,
                    pendingCount = pendingCount,
                )
            }

            // ---- Platform Owner console (PA companion) ----
            composable(Routes.PLATFORM_CONSOLE) {
                PlatformOwnerScreen(
                    capability = capability,
                    pendingCount = pendingCount,
                    conflictCount = conflictCount,
                    onSelectCapability = { selected ->
                        viewModel.selectCapability(selected)
                        navController.navigate(homeRouteFor(selected)) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                inclusive = true
                            }
                            launchSingleTop = true
                        }
                    },
                    onSyncNow = viewModel::syncNow,
                )
            }

            // ---- v1.2 Part III screens ----
            composable(Routes.DRIVER_EARNINGS) { EarningsScreen() }
            composable(Routes.DRIVER_INSPECTION) {
                VehicleInspectionScreen(
                    onSubmit = { answers, outcome ->
                        viewModel.submitVehicleInspection(answers, outcome)
                        navController.popBackStack()
                    },
                )
            }
            composable(Routes.DRIVER_SAFETY) { SafetyScreen() }
            composable(Routes.CUSTOMER_SHOP) {
                DiscoveryScreen(
                    pendingCount = pendingCount,
                    onOpenProduct = { navController.navigate(Routes.product(it)) },
                    onAddToCart = { itemId ->
                        viewModel.setCartQuantity(itemId, (cartQuantities[itemId] ?: 0) + 1)
                    },
                )
            }
            composable(
                route = Routes.CUSTOMER_PRODUCT,
                arguments = listOf(navArgument("itemId") { type = NavType.StringType }),
            ) { entry ->
                val itemId = entry.arguments?.getString("itemId").orEmpty()
                ProductDetailScreen(
                    item = DemoData.catalog.firstOrNull { it.id == itemId },
                    onAddToCart = { id ->
                        viewModel.setCartQuantity(id, (cartQuantities[id] ?: 0) + 1)
                        navController.navigate(Routes.CUSTOMER_CART)
                    },
                )
            }
            composable(Routes.CUSTOMER_CART) {
                CartScreen(
                    quantities = cartQuantities,
                    onSetQuantity = viewModel::setCartQuantity,
                    onCheckout = { navController.navigate(Routes.CUSTOMER_CHECKOUT) },
                )
            }
            composable(Routes.CUSTOMER_CHECKOUT) {
                CheckoutScreen(
                    quantities = cartQuantities,
                    onPlaceOrder = { lines, total, currency, address ->
                        viewModel.submitCheckout(lines, total, currency, address)
                        navController.navigate(Routes.CUSTOMER_ORDERS) {
                            popUpTo(Routes.CUSTOMER_HOME)
                        }
                    },
                )
            }
            composable(Routes.CUSTOMER_ORDERS) {
                CustomerOrdersScreen(
                    onOpenSupport = { navController.navigate(Routes.CUSTOMER_SUPPORT) },
                )
            }
            composable(Routes.CUSTOMER_SUPPORT) {
                SupportCaseScreen(
                    onSubmit = { subject, message ->
                        viewModel.submitSupportCase(subject, message)
                        navController.popBackStack()
                    },
                )
            }
            composable(Routes.OWNER_CATALOG) {
                CatalogScreen(
                    pendingCount = pendingCount,
                    onTogglePublish = viewModel::toggleCatalogItem,
                    onOpenInventory = { navController.navigate(Routes.OWNER_INVENTORY) },
                )
            }
            composable(Routes.OWNER_INVENTORY) { InventoryScreen() }
            composable(Routes.OWNER_ORDERS) {
                MerchantOrdersScreen(
                    pendingCount = pendingCount,
                    onOrderAction = viewModel::merchantOrderAction,
                )
            }
            composable(Routes.SETTINGS_LANGUAGE) {
                LanguageSettingsScreen(
                    selectedCode = languageCode,
                    onSelect = viewModel::selectLanguage,
                )
            }

            // ---- Specified screens not yet built: routed placeholders ----
            composable(
                route = "placeholder/{specId}",
                arguments = listOf(navArgument("specId") { type = NavType.StringType }),
            ) { entry ->
                val specId = entry.arguments?.getString("specId").orEmpty()
                when {
                    DriverPlaceholders.screens.any { it.first == specId } ->
                        DriverPlaceholderScreen(specId)
                    CustomerPlaceholders.screens.any { it.first == specId } ->
                        CustomerPlaceholderScreen(specId)
                    OwnerPlaceholders.screens.any { it.first == specId } ->
                        OwnerPlaceholderScreen(specId)
                    else -> DriverPlaceholderScreen(specId)
                }
            }
        }
    }
}
