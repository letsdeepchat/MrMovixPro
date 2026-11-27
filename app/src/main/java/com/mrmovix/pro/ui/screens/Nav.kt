package com.mrmovix.pro.ui.screens

import android.content.Context
import android.net.Uri
import androidx.navigation.NavController
import com.mrmovix.pro.player.PlayerActivity

class Nav(private val nav: NavController, private val context: Context) {
    fun details(id: String) = nav.navigate("details/${Uri.encode(id)}")
    fun category(name: String) = nav.navigate("category/${Uri.encode(name)}")
    fun route(r: String) = nav.navigate(r)
    fun back() = nav.popBackStack()
    fun play(id: String, streamIndex: Int = -1) = context.startActivity(PlayerActivity.intent(context, id, streamIndex))
}
