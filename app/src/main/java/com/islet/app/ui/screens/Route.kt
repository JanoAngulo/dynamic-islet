package com.islet.app.ui.screens

sealed interface Route {
    data object Onboarding : Route
    data object Home : Route
    data object Notifications : Route
    data object Apps : Route
    data class AppDetail(val pkg: String) : Route
    data object Events : Route
    data object Behavior : Route
    data object QuickApps : Route
    data object PauseApps : Route
    data object Appearance : Route
    data object AppColors : Route
    data object Position : Route
    data object Lockscreen : Route
    data object Calls : Route
    data object Help : Route
}
