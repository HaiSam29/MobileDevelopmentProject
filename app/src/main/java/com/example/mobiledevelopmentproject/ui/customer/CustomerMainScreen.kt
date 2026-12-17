package com.example.mobiledevelopmentproject.ui.customer

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.mobiledevelopmentproject.R
import com.example.mobiledevelopmentproject.ui.discover.DiscoverScreen
import com.example.mobiledevelopmentproject.ui.discover.DiscoverViewModel
import com.example.mobiledevelopmentproject.ui.favorites.FavoritesScreen
import com.example.mobiledevelopmentproject.ui.map.MapScreen
import com.example.mobiledevelopmentproject.ui.map.MapViewModel
import com.example.mobiledevelopmentproject.ui.orders.OrdersScreen

// De vier tabs van de klant. Elke tab heeft een eigen route, label en icoon.
// De volgorde hier is ook de volgorde in de navigatiebalk.
enum class CustomerTab(
    val route: String,
    @StringRes val label: Int,
    @DrawableRes val icon: Int
) {
    DISCOVER("discover", R.string.tab_discover, R.drawable.ic_tab_discover),
    MAP("map", R.string.tab_map, R.drawable.ic_tab_map),
    ORDERS("orders", R.string.tab_orders, R.drawable.ic_tab_orders),
    FAVORITES("favorites", R.string.tab_favorites, R.drawable.ic_tab_favorites)
}

// Het hoofdscherm van de klant: de navigatiebalk onderaan met daarboven de gekozen tab.
// De tabs hebben een eigen NavHost met een eigen navController. Zo krijgt enkel de klant
// de navigatiebalk, en blijft de NavHost van de app (inloggen, rollen) ongewijzigd.
@Composable
fun CustomerMainScreen(
    name: String,
    onLoggedOut: () -> Unit,
    // Tik op een pakket: AppNavHost opent het detailscherm, buiten de tabs.
    onBagClick: (bagId: String) -> Unit
) {
    // rememberNavController bewaart de back-stack in de saved state:
    // de gekozen tab overleeft dus een rotatie.
    val tabNavController = rememberNavController()

    // Eén MapViewModel voor Ontdekken én Kaart. Hij wordt hier gemaakt, buiten de NavHost
    // van de tabs: hij hoort dan bij het klantscherm zelf en niet bij één tab.
    // Zo tonen beide tabs dezelfde locatie, overleeft hij een rotatie,
    // en verdwijnt hij bij uitloggen samen met het klantscherm.
    val mapViewModel: MapViewModel = viewModel(factory = MapViewModel.Factory)

    // Om dezelfde reden ook één DiscoverViewModel: Ontdekken en Kaart tonen allebei
    // "Pakketten in de buurt van {gemeente}". Zo wordt de gemeente maar één keer opgezocht.
    val discoverViewModel: DiscoverViewModel = viewModel(factory = DiscoverViewModel.Factory)

    Scaffold(
        bottomBar = { CustomerNavigationBar(tabNavController) },
        // Geen ruimte voor de statusbalk hier: de schermen in de tabs doen dat zelf,
        // in hun eigen achtergrondkleur. innerPadding is dan enkel de hoogte van de balk.
        contentWindowInsets = WindowInsets(0)
    ) { innerPadding ->
        NavHost(
            navController = tabNavController,
            startDestination = CustomerTab.DISCOVER.route,
            // consumeWindowInsets: de schermen in de tabs hebben een eigen Scaffold. Zonder dit
            // tellen die de ruimte voor de systeembalk onderaan nog eens bij, met een gat als gevolg.
            modifier = Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
        ) {
            // Ontdekken: de kop met de gemeente, met daaronder het scherm van Mohamed.
            composable(CustomerTab.DISCOVER.route) {
                DiscoverScreen(
                    name = name,
                    mapViewModel = mapViewModel,
                    onLoggedOut = onLoggedOut,
                    onBagClick = onBagClick,
                    onOrdersClick = { tabNavController.navigateToTab(CustomerTab.ORDERS) },
                    viewModel = discoverViewModel
                )
            }
            composable(CustomerTab.MAP.route) {
                MapScreen(
                    viewModel = mapViewModel,
                    discoverViewModel = discoverViewModel,
                    onBagClick = onBagClick
                )
            }
            composable(CustomerTab.ORDERS.route) {
                // K10 (Mohamed): de knop bij een lege lijst brengt de klant naar Ontdekken.
                OrdersScreen(onDiscoverClick = { tabNavController.navigateToTab(CustomerTab.DISCOVER) })
            }
            composable(CustomerTab.FAVORITES.route) {
                FavoritesScreen()
            }
        }
    }
}

@Composable
private fun CustomerNavigationBar(navController: NavController) {
    // De balk leest de huidige route uit de navController, zo is er maar één bron
    // voor "welke tab is gekozen" en klopt die ook na Terug of een rotatie.
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
        CustomerTab.entries.forEach { tab ->
            val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
            NavigationBarItem(
                selected = selected,
                onClick = { navController.navigateToTab(tab) },
                // contentDescription null: het label eronder zegt al wat de tab is.
                icon = { Icon(painter = painterResource(tab.icon), contentDescription = null) },
                label = { Text(text = stringResource(tab.label)) }
            )
        }
    }
}

// Wisselen van tab zonder een stapel op te bouwen:
// - popUpTo(start): alles boven Ontdekken gaat van de back-stack. Terug vanuit een tab gaat
//   dus naar Ontdekken, en Terug vanuit Ontdekken sluit de app.
// - saveState / restoreState: de staat van een tab (bv. de kaartpositie) wordt bewaard
//   en teruggezet als je later naar die tab terugkeert.
// - launchSingleTop: nog eens op de huidige tab tikken maakt geen tweede kopie.
private fun NavController.navigateToTab(tab: CustomerTab) {
    navigate(tab.route) {
        popUpTo(graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}
