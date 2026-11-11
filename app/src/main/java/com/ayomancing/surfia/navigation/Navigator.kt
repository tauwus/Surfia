package com.ayomancing.surfia.navigation

import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey

/*
 * Back stack moves used by the app. The stack is a snapshot list, so changing it recomposes
 * NavDisplay; it is never left empty.
 */

/** Opens [route] on top of the current screen. */
fun NavBackStack<NavKey>.navigate(route: Route) {
    if (lastOrNull() != route) add(route)
}

/** Closes the current screen; does nothing on the last one (system back then leaves the app). */
fun NavBackStack<NavKey>.pop() {
    if (size > 1) removeAt(lastIndex)
}

/** Starts over at [routes] (after login, logout, choosing a role): nothing to go back to. */
fun NavBackStack<NavKey>.resetTo(vararg routes: Route) {
    require(routes.isNotEmpty())
    addAll(routes)
    repeat(size - routes.size) { removeAt(0) }
}

/**
 * Bottom-bar tab switch. Home is the parent's root: from Data Anak or Profil, back returns
 * to Home and then leaves the app, as Android's tab guidelines suggest.
 */
fun NavBackStack<NavKey>.selectTab(tab: Route) {
    if (lastOrNull() == tab) return
    if (tab == Route.Home) resetTo(Route.Home) else resetTo(Route.Home, tab)
}

/** Back from Register: to the Login below it if there is one, else replace Register with Login. */
fun NavBackStack<NavKey>.backToLogin() {
    if (getOrNull(lastIndex - 1) == Route.Login) pop() else set(lastIndex, Route.Login)
}
