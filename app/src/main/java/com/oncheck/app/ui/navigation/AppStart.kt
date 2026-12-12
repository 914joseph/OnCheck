package com.oncheck.app.ui.navigation

import com.oncheck.app.domain.model.Session

/** Primeira tela do app em cada abertura. */
enum class AppStart {
    Welcome,
    Main,
}

/** `null` enquanto a sessão ainda está sendo lida: ainda não dá para escolher. */
fun Session.toAppStart(): AppStart? =
    when (this) {
        Session.Loading -> null
        Session.Undecided -> AppStart.Welcome
        Session.Guest,
        is Session.Authenticated,
        -> AppStart.Main
    }
