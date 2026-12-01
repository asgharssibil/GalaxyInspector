#!/system/bin/sh
# Read-only diagnostic snapshot. No private app data, no settings changes.
prop() { v=$(getprop "$2" 2>/dev/null); [ -n "$v" ] && printf '%s=%s\n' "$1" "$v"; }
readone() { k=$1; shift; for p in "$@"; do v=$(cat "$p" 2>/dev/null | tr '\r\n' ' '); if [ -n "$v" ] && [ -n "$(printf '%s' "$v" | tr -d ' ')" ]; then printf '%s=%s\n' "$k" "$v"; return; fi; done; }
[ "$(id -u)" = 2000 ] || { echo GI_SHELL_NOT_2000; exit 1; }
echo 'GI_SCAN_V5_BEGIN'
printf 'scan_uid=%s\n' "$(id -u)"
printf 'capture_utc=%s\n' "$(date -u +%Y-%m-%dT%H:%M:%SZ)"
prop device_model ro.product.model
prop device_serial ro.serialno
prop csc ro.csc.sales_code
prop knox ro.boot.warranty_bit
prop verified_boot ro.boot.verifiedbootstate
prop bootloader_locked ro.boot.flash.locked
printf 'boot_count=%s\n' "$(settings get global boot_count 2>/dev/null)"
echo '--- dumpsys battery ---'
dumpsys -t 5 battery 2>&1
B=/sys/class/power_supply/battery
readone shell_asoc "$B/fg_asoc"
readone shell_bsoh "$B/battery_bsoh"
readone shell_first_use "$B/batt_first_use_date" "$B/first_use_date"
readone shell_manufacture "$B/manufacture_date"
readone shell_cycle "$B/cycle_count"
readone shell_bms_cycle /sys/class/power_supply/bms/cycle_count
readone battery_serial "$B/serial_number"
readone battery_vendor "$B/manufacturer"
readone battery_type "$B/batt_type"
readone battery_auth "$B/authentic"
readone full_charge "$B/charge_full"
readone design_charge "$B/charge_full_design"
readone panel /sys/class/lcd/panel/lcd_type
readone panel_id /sys/class/lcd/panel/window_type
readone camera_rear /sys/class/camera/rear/rear_camfw
readone camera_front /sys/class/camera/front/front_camfw
readone camera_rear_module /sys/class/camera/rear/rear_moduleid
readone camera_front_module /sys/class/camera/front/front_moduleid
readone ufs_life /sys/class/scsi_host/host0/lt /sys/class/scsi_host/host0/device/life_time
readone ufs_eol /sys/class/scsi_host/host0/eol
readone ufs_model /sys/class/scsi_device/0:0:0:0/device/model
readone ufs_serial /sys/class/scsi_host/host0/unique_number

# Additional read-only information, no user data.
prop oneui ro.build.version.oneui
prop android ro.build.version.release
prop security_patch ro.build.version.security_patch
prop baseband gsm.version.baseband
prop build_fingerprint ro.build.fingerprint
prop soc_model ro.soc.model
prop soc_maker ro.soc.manufacturer
prop selinux ro.build.selinux
readone battery_status "$B/status"
readone battery_health "$B/health"
readone battery_current "$B/current_now"
readone battery_voltage "$B/voltage_now"
readone battery_charge_counter "$B/charge_counter"
readone battery_temp "$B/temp"
readone battery_cycle_raw "$B/battery_cycle"
readone battery_manufacturer_date "$B/batt_manufacture_date"
readone ufs_revision /sys/class/scsi_device/0:0:0:0/device/rev
readone ufs_vendor /sys/class/scsi_device/0:0:0:0/device/vendor
readone camera_tele_module /sys/class/camera/rear/rear3_moduleid
readone camera_wide_module /sys/class/camera/rear/rear2_moduleid
readone panel_secondary /sys/class/lcd/panel/manufacture_code
readone kernel_uptime /proc/uptime
printf 'selinux_actual=%s\n' "$(getenforce 2>/dev/null)"
# Candidate read-only OEM nodes; availability depends on firmware. Never claim presence if blocked.
readone battery_qr "$B/batt_qr_code" "$B/qr_code"
readone battery_id_alt "$B/batt_serial_number" "$B/battery_serial_number"
readone battery_factory_date "$B/batt_factory_date" "$B/batt_manufacture_date"
readone panel_unique_id /sys/class/lcd/panel/unique_id /sys/class/lcd/panel/octa_id
readone panel_manufacture /sys/class/lcd/panel/manufacture_date
readone touch_vendor /sys/class/sec/tsp/vendor /sys/class/sec/tsp/tsp_vendor
readone touch_fw /sys/class/sec/tsp/firmware_version /sys/class/sec/tsp/fw_ver_ic
prop board_serial ro.boot.board_serialno
readone ufs_alt_serial /sys/class/scsi_device/0:0:0:0/device/serial
readone fingerprint_type /sys/class/fingerprint/fingerprint/type /sys/class/fingerprint/fingerprint/sensor_type
readone fingerprint_sensor /sys/class/fingerprint/fingerprint/name
readone camera_rear_sensor /sys/class/camera/rear/rear_sensorid
readone camera_front_sensor /sys/class/camera/front/front_sensorid
echo 'GI_SCAN_V5_END'
