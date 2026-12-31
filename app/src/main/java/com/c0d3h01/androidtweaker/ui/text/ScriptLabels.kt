package com.c0d3h01.androidtweaker.ui.text

import androidx.annotation.StringRes
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.scripts.ScriptRisk

@get:StringRes val ScriptRisk.label: Int
  get() = when (this) {
    ScriptRisk.PARTITIONS -> R.string.risk_partitions
    ScriptRisk.SYSTEM -> R.string.risk_system
    ScriptRisk.DELETES -> R.string.risk_deletes
    ScriptRisk.SECURITY -> R.string.risk_security
    ScriptRisk.HEAT -> R.string.risk_heat
    ScriptRisk.RESTARTS -> R.string.risk_restarts
    ScriptRisk.NETWORK -> R.string.risk_network
    ScriptRisk.APPS -> R.string.risk_apps
    ScriptRisk.HIDDEN -> R.string.risk_hidden
  }

/** What can go wrong with it. */
@get:StringRes val ScriptRisk.body: Int
  get() = when (this) {
    ScriptRisk.PARTITIONS -> R.string.risk_partitions_body
    ScriptRisk.SYSTEM -> R.string.risk_system_body
    ScriptRisk.DELETES -> R.string.risk_deletes_body
    ScriptRisk.SECURITY -> R.string.risk_security_body
    ScriptRisk.HEAT -> R.string.risk_heat_body
    ScriptRisk.RESTARTS -> R.string.risk_restarts_body
    ScriptRisk.NETWORK -> R.string.risk_network_body
    ScriptRisk.APPS -> R.string.risk_apps_body
    ScriptRisk.HIDDEN -> R.string.risk_hidden_body
  }
