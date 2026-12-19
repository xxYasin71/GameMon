# GameMon örnekleyici. Başlık (MODE, ZONES, WANT_*) uygulama tarafından eklenir.
# Yalnızca istenen bölümler okunur; kapalı bilgiler için hiçbir komut çalışmaz.
exec 2>/dev/null

if [ "$MODE" = "discover" ]; then
  for z in /sys/class/thermal/thermal_zone*; do
    echo "$z $(cat "$z/type")"
  done
  exit 0
fi

if [ "$WANT_STAT" = "1" ]; then
  echo "@@STAT"
  head -n 1 /proc/stat
fi

if [ "$WANT_CPUF" = "1" ]; then
  echo "@@CPUF"
  cat /sys/devices/system/cpu/cpu[0-9]*/cpufreq/scaling_cur_freq
fi

if [ -n "$ZONES" ]; then
  echo "@@ZONES"
  for z in $ZONES; do
    echo "$z $(cat "$z/temp")"
  done
fi

if [ "$WANT_DT" = "1" ]; then
  echo "@@DT"
  dumpsys thermalservice | grep 'mValue='
fi

if [ "$WANT_GPU" = "1" ]; then
  echo "@@GPU"
  for f in /sys/class/kgsl/kgsl-3d0/gpu_busy_percentage /sys/class/kgsl/kgsl-3d0/gpubusy /sys/kernel/gpu/gpu_busy /sys/kernel/ged/hal/gpu_utilization /proc/mali/utilization /sys/devices/platform/*mali*/utilization /sys/devices/platform/*mali*/utilisation /sys/devices/platform/soc/*mali*/utilization /sys/devices/platform/soc/*mali*/utilisation /sys/devices/platform/*/*mali*/utilization /sys/devices/platform/*/*mali*/utilisation; do
    [ -r "$f" ] && echo "$f $(cat "$f")"
  done
fi

if [ "$WANT_GPUF" = "1" ]; then
  echo "@@GPUF"
  for f in /sys/class/devfreq/48000000.mali/cur_freq /sys/devices/platform/soc/48000000.mali/devfreq/48000000.mali/cur_freq /sys/class/kgsl/kgsl-3d0/gpuclk /sys/class/kgsl/kgsl-3d0/devfreq/cur_freq /sys/class/devfreq/*mali*/cur_freq /sys/class/devfreq/*gpu*/cur_freq /sys/devices/platform/*mali*/devfreq/*/cur_freq /sys/devices/platform/soc/*mali*/devfreq/*/cur_freq /sys/kernel/ged/hal/current_freqency; do
    [ -r "$f" ] && echo "$f $(cat "$f")"
  done
fi

# Android 12+ SurfaceFlinger TimeStats ile gerçek sunulan kareleri say.
if [ "$WANT_TS_START" = "1" ]; then
  dumpsys SurfaceFlinger --timestats -clear -enable >/dev/null 2>&1
fi

if [ "$WANT_FG" = "1" ]; then
  echo "@@FG"
  dumpsys activity activities | grep 'ResumedActivity' | head -n 12
fi

if [ "$WANT_TS" = "1" ]; then
  # Kare sayacı zamanı: dump'ın hemen öncesi ve sonrası /proc/uptime (kabuk gecikmesinden bağımsız).
  echo "@@TT"
  head -n 1 /proc/uptime
  echo "@@TS"
  dumpsys SurfaceFlinger --timestats -dump 2>/dev/null
  echo "@@TT2"
  head -n 1 /proc/uptime
fi

echo "@@END"
