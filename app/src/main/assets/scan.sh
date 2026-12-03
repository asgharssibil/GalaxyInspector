#!/system/bin/sh
# Read-only diagnostic snapshot. No private app data, no settings changes.
prop() { v=$(getprop "$2" 2>/dev/null); [ -n "$v" ] && printf '%s=%s\n' "$1" "$v"; }
readone() { k=$1; shift; for p in "$@"; do v=$(cat "$p" 2>/dev/null | tr '\r\n' ' '); if [ -n "$v" ] && [ -n "$(printf '%s' "$v" | tr -d ' ')" ]; then printf '%s=%s\n' "$k" "$v"; return; fi; done; }
[ "$(id -u)" = 2000 ] || { echo GI_SHELL_NOT_2000; exit 1; }
echo 'GI_SCAN_V5_BEGIN'
printf 'scan_uid=%s\n' "$(id -u)"
printf 'capture_utc=%s\n' "$(date -u +%Y-%m-%dT%H:%M:%SZ)"
prop device_model ro.product.model
prop device_brand ro.product.brand
prop device_manufacturer ro.product.manufacturer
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
# Portable power_supply fields (same battery node for ratio).
readone generic_cycle "$B/cycle_count"
readone generic_full "$B/charge_full"
readone generic_design "$B/charge_full_design"
readone generic_battery_serial "$B/serial_number"
readone generic_battery_status "$B/status"
readone generic_battery_health "$B/health"
readone generic_panel_name /sys/class/graphics/fb0/msm_fb_panel_info /sys/class/drm/card0-DSI-1/panel_name
readone emmc_serial /sys/block/mmcblk0/device/serial
readone emmc_model /sys/block/mmcblk0/device/name
readone emmc_life /sys/block/mmcblk0/device/life_time
readone emmc_eol /sys/block/mmcblk0/device/pre_eol_info
# OEM adapters: candidate paths; no undocumented conversion.
brand="$(getprop ro.product.brand | tr '[:upper:]' '[:lower:]')"
manufacturer="$(getprop ro.product.manufacturer | tr '[:upper:]' '[:lower:]')"
case "$brand $manufacturer" in
 *samsung*) echo oem_profile=samsung; prop oem_ui ro.build.version.oneui;;
 *xiaomi*|*redmi*|*poco*|*blackshark*) echo oem_profile=xiaomi
   prop oem_ui ro.mi.os.version.name
   readone oem_cycle /sys/class/power_supply/bms/cycle_count
   readone oem_health_raw /sys/class/power_supply/bms/soh
   readone oem_fcc_raw /sys/class/power_supply/bms/charge_full
   readone oem_design_raw /sys/class/power_supply/bms/charge_full_design;;
 *google*) echo oem_profile=pixel
   readone oem_cycle /sys/class/power_supply/bms/cycle_count
   readone oem_health_raw /sys/class/power_supply/battery/health
   readone oem_fcc_raw /sys/class/power_supply/bms/charge_full;;
 *oneplus*|*oppo*|*realme*) echo oem_profile=oplus
   prop oem_ui ro.build.version.oplusrom
   readone oem_cycle /sys/class/power_supply/bms/cycle_count
   readone oem_health_raw /sys/class/power_supply/battery/soh /sys/class/power_supply/bms/soh
   readone oem_fcc_raw /sys/class/power_supply/bms/charge_full;;
 *vivo*|*iqoo*) echo oem_profile=vivo
   prop oem_ui ro.vivo.os.version
   readone oem_cycle /sys/class/power_supply/bms/cycle_count
   readone oem_health_raw /sys/class/power_supply/bms/soh;;
 *motorola*|*lenovo*) echo oem_profile=motorola
   readone oem_cycle /sys/class/power_supply/bms/cycle_count
   readone oem_health_raw /sys/class/power_supply/battery/health;;
 *huawei*|*honor*) echo oem_profile=huawei
   prop oem_ui ro.build.version.emui
   readone oem_cycle /sys/class/power_supply/bms/cycle_count
   readone oem_health_raw /sys/class/power_supply/Battery/health;;
 *nothing*) echo oem_profile=nothing
   prop oem_ui ro.nothing.version
   readone oem_cycle /sys/class/power_supply/bms/cycle_count
   readone oem_health_raw /sys/class/power_supply/bms/soh;;
 *) echo oem_profile=generic;;
esac

# Factory and repair evidence, read-only. No calibration/reset commands.
# Every unavailable probe remains absent, never interpreted as "original".
echo 'forensic_scan_version=1'
# Record individual paths so evidence has provenance. Do not dump EFS or user logs.
probe() {
 k=$1; shift
 for p in "$@"; do
  v=$(timeout 2 cat "$p" 2>/dev/null | head -c 512 | tr '\r\n' ' ')
  if [ -n "$v" ] && [ -n "$(printf '%s' "$v" | tr -d ' ')" ]; then
   printf '%s=%s\n%s_path=%s\n' "$k" "$v" "$k" "$p"
   return
  fi
 done
}
probe forensic_panel_octa /sys/class/lcd/panel/octa_id /sys/class/lcd/panel0/octa_id /sys/class/lcd/panel1/octa_id
probe forensic_panel_cell /sys/class/lcd/panel/cell_id /sys/class/lcd/panel0/cell_id
probe forensic_panel_date /sys/class/lcd/panel/manufacture_date /sys/class/lcd/panel0/manufacture_date
probe forensic_rear_info /sys/class/camera/rear/rear_moduleinfo
probe forensic_rear_af /sys/class/camera/rear/rear_afcal
probe forensic_rear_paf /sys/class/camera/rear/rear_f2_paf_cal_check
probe forensic_front_af /sys/class/camera/front/front_afcal
probe forensic_front_info /sys/class/camera/front/front_caminfo
probe forensic_wide_info /sys/class/camera/rear/rear2_moduleinfo
probe forensic_tele_info /sys/class/camera/rear/rear3_moduleinfo
probe forensic_battery_id "$B/batt_serial_number" "$B/serial_number"
probe forensic_battery_auth "$B/authentic"
# Collect only numeric healthd EFS buffer lines, bounded to a few recent entries.
# No raw bugreport, broad logcat or private partition access.
case "$brand $manufacturer" in
 *samsung*)
  logs=$(timeout 5 logcat -d -t 600 -s healthd:I 2>/dev/null | grep -E 'healthd.*efs_buf:[[:space:]]*[-0-9 ]+$' | tail -n 1)
  if [ -n "$logs" ]; then printf 'forensic_efs_raw=%s\n' "$(printf '%s' "$logs" | sed 's/.*efs_buf:[[:space:]]*//' | head -c 300)"; fi
  repair=$(timeout 3 service list 2>/dev/null | grep -Ei 'repair|replacement|part.?history|calibration' | cut -c 1-200 | head -n 12 | tr '\r\n' ';')
  if [ -n "$repair" ]; then printf 'forensic_repair_services=%s\n' "$repair"; fi
  if timeout 3 pm path com.samsung.android.app.repaircal 2>/dev/null | grep -q '^package:'; then echo 'forensic_repair_app=present'; fi
  if timeout 3 pm path com.samsung.android.app.repair 2>/dev/null | grep -q '^package:'; then echo 'forensic_repair_app_alt=present'; fi
 ;;
esac
echo 'forensic_scan_complete=1'

echo 'GI_SCAN_V5_END'
