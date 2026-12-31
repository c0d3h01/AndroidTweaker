#!/system/bin/sh
# name: Priorities
# about: Who goes first when apps compete for the CPU. Lower numbers go first.

# Part of a process name, and its priority. One that is already stronger stays.
priority system_server     -5
priority com.miui.home     -5
priority launcher          -5
priority lawnchair         -5
priority watchapp          -5
priority trebuchet         -5
priority dialer            -1
priority keyboard          -1
priority inputmethod       -1
priority com.android.phone -1
priority fluid             -9
priority composer          -10
priority surfaceflinger    -10
priority msm_irqbalance    -6
priority kgsl_worker       -9
priority kswapd0           1
priority ksmd              1
priority android.gms       6
