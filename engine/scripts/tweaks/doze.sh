#!/system/bin/sh
# name: Rest
# about: Battery lets the phone rest earlier, which can delay messages. Your own timings stay.

# If you change these, apply another mode first: only this exact text is taken back.
times=inactive_to=60000,sensing_to=0,locating_to=0,location_accuracy=2000
times=$times,motion_inactive_to=0,idle_after_inactive_to=0,idle_pending_to=60000,max_idle_pending_to=120000
times=$times,idle_pending_factor=2.0,idle_to=900000,max_idle_to=21600000,idle_factor=2.0
times=$times,max_temp_app_whitelist_duration=60000,mms_temp_app_whitelist_duration=30000
times=$times,sms_temp_app_whitelist_duration=20000,light_after_inactive_to=10000,light_pre_idle_to=60000
times=$times,light_idle_to=180000,light_idle_factor=2.0,light_max_idle_to=900000
times=$times,light_idle_maintenance_min_budget=30000,light_idle_maintenance_max_budget=60000

now=$(setting get global device_idle_constants)
if [ "$MODE" = battery ]; then
  # Android shows "null" for a setting that isn't there.
  if [ "${now:-null}" = null ] || [ "$now" = "$times" ]; then
    setting put global device_idle_constants "$times"
    log "doze: aggressive idle timings on"
  else
    log "doze: kept your own idle timings"
  fi
  later dumpsys deviceidle enable all
elif [ "$now" = "$times" ]; then
  setting delete global device_idle_constants
fi
