package com.mangareader.app


import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup
import android.view.animation.AnimationUtils
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder

class MainActivity : AppCompatActivity() {
    private lateinit var store: Store
    private lateinit var content: LinearLayout
    private lateinit var nav: BottomNavigationView

    override fun onCreate(savedInstanceState: Bundle?) {
        store = Store(this)
        store.applyTheme()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        applyInsets(findViewById(R.id.root))
        content = findViewById(R.id.content)
        nav = findViewById(R.id.nav)
        savedInstanceState?.let { nav.selectedItemId = it.getInt("tab", R.id.tab_home) }
        nav.setOnItemSelectedListener {
            render(it.itemId)
            content.startAnimation(AnimationUtils.loadAnimation(this, R.anim.fade_in))
            true
        }
    }

    override fun onResume() {
        super.onResume()
        render(nav.selectedItemId)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("tab", nav.selectedItemId)
    }

    private fun render(tab: Int) {
        content.removeAllViews()
        when (tab) {
            R.id.tab_history -> urls("history", "Riwayat")
            R.id.tab_bookmark -> urls("bookmarks", "Bookmark")
            R.id.tab_settings -> settings()
            else -> home()
        }
    }

    private fun home() {
        button("Mulai Baca") { read(null) }
        button("Riwayat") { nav.selectedItemId = R.id.tab_history }
        heading("Situs Favorit")
        val favorites = store.list("favorites")
        if (favorites.isEmpty()) note("Belum ada situs. Tambahkan alamat favoritmu.")
        favorites.forEach { entry ->
            val name = entry.substringBefore('\n')
            val url = entry.substringAfter('\n')
            button("$name\n$url", { confirm("Hapus $name?") { store.remove("favorites", entry) } }) { read(url) }
        }
        button("+ Tambah situs") { addFavorite() }
        if (favorites.isNotEmpty()) note("Tahan untuk menghapus.")
    }

    private fun urls(key: String, label: String) {
        heading(label)
        val list = store.list(key)
        if (list.isEmpty()) note("Masih kosong.") else note("Tahan untuk menghapus.")
        list.forEach { url ->
            button(url, { confirm("Hapus item ini?") { store.remove(key, url) } }) { read(url) }
        }
    }

    private fun settings() {
        heading("Pengaturan")
        val themes = listOf(
            "Ikuti sistem" to AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM,
            "Terang" to AppCompatDelegate.MODE_NIGHT_NO,
            "Gelap" to AppCompatDelegate.MODE_NIGHT_YES
        )
        themes.forEach { (label, mode) ->
            button((if (store.theme == mode) "✓ " else "") + "Tema: " + label) {
                store.theme = mode
                store.applyTheme()
                render(nav.selectedItemId)
            }
        }
        button("Blokir iklan: " + onOff(store.adblock)) {
            store.adblock = !store.adblock
            render(nav.selectedItemId)
        }
        button("Fullscreen saat scroll: " + onOff(store.immersive)) {
            store.immersive = !store.immersive
            render(nav.selectedItemId)
        }
        button("Hapus riwayat") { confirm("Hapus semua riwayat?") { store.clear("history") } }
        val version = packageManager.getPackageInfo(packageName, 0).versionName
        note("MangaReader $version\nBrowser baca tanpa konten bawaan.")
    }

    private fun onOff(on: Boolean) = if (on) "aktif" else "mati"

    private fun read(url: String?) {
        startActivity(Intent(this, ReaderActivity::class.java).putExtra("url", url))
        @Suppress("DEPRECATION")
        overridePendingTransition(R.anim.slide_in, R.anim.fade_out)
    }

    private fun addFavorite() {
        val name = EditText(this).apply { hint = "Nama"; setSingleLine() }
        val url = EditText(this).apply { hint = "https://…"; setSingleLine() }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 16, 48, 0)
            addView(name)
            addView(url)
        }
        MaterialAlertDialogBuilder(this).setTitle("Tambah situs").setView(box)
            .setNegativeButton("Batal", null)
            .setPositiveButton("Simpan") { _, _ ->
                val address = url.text.toString().trim()
                if (address.isNotEmpty()) {
                    val label = name.text.toString().trim().ifEmpty { address }
                    store.add("favorites", label + "\n" + address)
                    render(nav.selectedItemId)
                }
            }.show()
    }

    private fun confirm(message: String, action: () -> Unit) {
        MaterialAlertDialogBuilder(this).setMessage(message)
            .setNegativeButton("Batal", null)
            .setPositiveButton("Hapus") { _, _ -> action(); render(nav.selectedItemId) }
            .show()
    }

    private fun heading(label: String) =
        content.addView(TextView(this).apply { text = label; textSize = 20f; setPadding(0, 32, 0, 16) })

    private fun note(label: String) =
        content.addView(TextView(this).apply { text = label; setPadding(0, 8, 0, 8) })

    private fun button(label: String, onHold: (() -> Unit)? = null, action: () -> Unit) {
        val b = MaterialButton(this)
        b.text = label
        b.isAllCaps = false
        b.maxLines = 3
        b.cornerRadius = (20 * resources.displayMetrics.density).toInt()
        b.setOnClickListener { action() }
        if (onHold != null) b.setOnLongClickListener { onHold(); true }
        content.addView(b, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }
}
