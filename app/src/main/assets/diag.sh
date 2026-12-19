exec 2>&1
echo "== GameMon teshis raporu"
echo "uid=$(id -u) ctx=$(id -Z 2>/dev/null)"
echo "board=$(getprop ro.board.platform) soc=$(getprop ro.soc.model) hw=$(getprop ro.hardware) sdk=$(getprop ro.build.version.sdk) os=$(getprop ro.mi.os.version.name)"
sleep 10
echo "== FG"
dumpsys activity activities | grep 'ResumedActivity' | head -n 4
echo "== KATMANLAR"
dumpsys SurfaceFlinger --list | grep -v 'Background for' | head -n 30
echo "== TIMESTATS"
# GameMon servisinin etkinleştirdiği SurfaceFlinger kare sayaçlarını göster.
dumpsys SurfaceFlinger --timestats -dump 2>/dev/null | grep -E 'layerName|packageName|totalFrames|averageFPS|statsStart|statsEnd' | head -n 120
echo "== LATENCY"
dumpsys SurfaceFlinger --list | grep 'SurfaceView\[' | grep -v 'Background for' | head -n 3 | while read -r L; do
  N=$(echo "$L" | sed -e 's/^RequestedLayerState{[0-9a-f]* //' -e 's/ relativeParentId=.*$//' -e 's/ parentId=.*$//' -e 's/}$//')
  B=$(echo "$N" | sed 's/#[0-9]*$//')
  for V in "$B" "$N" "$B#0"; do
    echo "-- [$V]"
    dumpsys SurfaceFlinger --latency "$V" < /dev/null | head -n 4
  done
done
echo "== TERMAL BOLGELER"
for z in /sys/class/thermal/thermal_zone*; do
  echo "$(cat "$z/type") $(cat "$z/temp")"
done
echo "== THERMALSERVICE"
dumpsys thermalservice | grep 'mValue=' | head -n 40
echo "== GPU YOLLARI"
ls -d /sys/kernel/ged/hal /sys/kernel/gpu /sys/class/kgsl/kgsl-3d0 /sys/class/devfreq/* /sys/devices/platform/*mali* /sys/devices/platform/soc/*mali* /proc/gpufreq* /proc/mali 2>&1 | head -n 40
for f in /sys/kernel/ged/hal/gpu_utilization /sys/kernel/ged/hal/current_freqency /sys/class/devfreq/*/cur_freq; do
  echo "$f: $(cat "$f" 2>&1 | head -c 80)"
done
echo "== GPUFREQV2"
ls /proc/gpufreqv2 2>&1 | head -n 30
head -n 25 /proc/gpufreqv2/gpufreq_status 2>&1
echo "== MALI"
ls /sys/class/devfreq/48000000.mali 2>&1 | head -n 30
cat /sys/class/devfreq/48000000.mali/cur_freq 2>&1
echo "== BITTI"
