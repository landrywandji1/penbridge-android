package ca.huprinsystems.penbridge.ui

/** The set of top-level destinations. Navigation is a simple state machine in the ViewModel. */
sealed interface Screen {
    data object Connect : Screen
    data object Home : Screen
    data object Whiteboard : Screen
    data object Graphics : Screen
    data object Mirror : Screen
    data object Settings : Screen
}
