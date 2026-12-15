package com.boost.game

import android.os.Bundle
import android.widget.Button
import android.widget.CheckBox
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

class MainActivity : AppCompatActivity() {

    private lateinit var tvRamInfo: TextView
    private lateinit var tvRootStatus: TextView
    private lateinit var rvApps: RecyclerView
    private lateinit var cbForceStop: CheckBox
    private lateinit var cbDnd: CheckBox
    private lateinit var btnBoostLaunch: Button
    private lateinit var btnDisableDnd: Button

    private val prefs by lazy { getSharedPreferences("booster_prefs", MODE_PRIVATE) }
    private val protectedSet = mutableSetOf<String>()
    private val appList = mutableListOf<AppItem>()
    private lateinit var adapter: AppAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvRamInfo = findViewById(R.id.tvRamInfo)
        tvRootStatus = findViewById(R.id.tvRootStatus)
        rvApps = findViewById(R.id.rvApps)
        cbForceStop = findViewById(R.id.cbForceStop)
        cbDnd = findViewById(R.id.cbDnd)
        btnBoostLaunch = findViewById(R.id.btnBoostLaunch)
        btnDisableDnd = findViewById(R.id.btnDisableDnd)

        protectedSet.addAll(prefs.getStringSet("protected_pkgs", emptySet()) ?: emptySet())

        adapter = AppAdapter(appList) { item ->
            if (protectedSet.contains(item.packageName)) {
                protectedSet.remove(item.packageName)
                item.isProtected = false
                Toast.makeText(this, "Убрано из исключений: ${item.label}", Toast.LENGTH_SHORT).show()
            } else {
                protectedSet.add(item.packageName)
                item.isProtected = true
                Toast.makeText(this, "Защищено от закрытия: ${item.label}", Toast.LENGTH_SHORT).show()
            }
            prefs.edit().putStringSet("protected_pkgs", protectedSet.toSet()).apply()
            adapter.notifyDataSetChanged()
        }

        rvApps.layoutManager = LinearLayoutManager(this)
        rvApps.adapter = adapter

        refreshStatusAndApps()

        btnBoostLaunch.setOnClickListener {
            val selectedGame = appList.firstOrNull { it.isSelected }
            if (selectedGame == null) {
                Toast.makeText(this, "Выбери игру из списка", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val freeBefore = BoosterEngine.getFreeRamMb(this)
            if (cbDnd.isChecked) {
                BoosterEngine.setDoNotDisturb(this, true)
            }

            val closedCount = BoosterEngine.boostBackground(
                context = this,
                allApps = appList,
                protectedPackages = protectedSet,
                forceKillWithRoot = cbForceStop.isChecked
            )

            val freeAfter = BoosterEngine.getFreeRamMb(this)
            val delta = freeAfter - freeBefore
            Toast.makeText(
                this,
                "Обработано: $closedCount, ОЗУ: $freeAfter МБ (${if (delta >= 0) "+$delta" else "$delta"} МБ)",
                Toast.LENGTH_LONG
            ).show()

            BoosterEngine.launchApp(this, selectedGame.packageName)
        }

        btnDisableDnd.setOnClickListener {
            if (BoosterEngine.setDoNotDisturb(this, false)) {
                Toast.makeText(this, "Режим «Не беспокоить» выключен", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshStatusAndApps()
    }

    private fun refreshStatusAndApps() {
        val freeMb = BoosterEngine.getFreeRamMb(this)
        val totalMb = BoosterEngine.getTotalRamMb(this)
        tvRamInfo.text = "Свободно ОЗУ: $freeMb из $totalMb МБ"
        tvRootStatus.text = if (BoosterEngine.isRootAvailable()) "Root: OK" else "Root: Нет"

        appList.clear()
        appList.addAll(BoosterEngine.getInstalledApps(this, protectedSet))
        adapter.notifyDataSetChanged()
    }
}
