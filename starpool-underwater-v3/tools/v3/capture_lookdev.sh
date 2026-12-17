#!/usr/bin/env zsh
# Underwater World V3.1 — Automated Independent LookDev Capture Script (Tests 1–7 + Full Test 8)
# Fixes from QA Round 1:
#   - Locked neutral camera across ALL multi-frame motion sequences (04a/b/c, 06a/b/c, 07a/b/c)!
#   - Quarter/half-period spacing for unmistakable fish, seagrass & jellyfish motion delta!
set -euo pipefail

export PATH="/Users/simon/.npm-global/bin:$PATH"
export PICO_HOME='/Users/simon/Library/PICO/sdk'

DEVICE="emulator-5554"
PKG="com.yidianmofa.starpool.underwater"
ACT="com.yidianmofa.starpool.underwater/.platform.LaunchActivity"
MODE_FILE="/sdcard/Android/data/${PKG}/files/mode.txt"
OUT_LOOKDEV="/Users/simon/WorkBuddy/spaces/2026_11_23_23-04-04/starpool-underwater-v2/evidence/v3_lookdev"
OUT_FINAL="/Users/simon/WorkBuddy/spaces/2026_11_23_23-04-04/starpool-underwater-v2/evidence/v3_final"

mkdir -p "$OUT_LOOKDEV" "$OUT_FINAL"

launch_mode() {
  local mode="$1"
  echo ">>> Launching mode: $mode"
  adb -s "$DEVICE" shell "mkdir -p /sdcard/Android/data/${PKG}/files && printf '%s' '$mode' > '$MODE_FILE'"
  adb -s "$DEVICE" shell am force-stop "$PKG"
  sleep 0.5
  adb -s "$DEVICE" logcat -c
  pico-cli camera reset -d "$DEVICE" >/dev/null 2>&1 || true
  adb -s "$DEVICE" shell am start -n "$ACT" >/dev/null
  local waited=0
  while [ "$waited" -lt 30 ]; do
    if adb -s "$DEVICE" logcat -d -s UnderwaterV3:I | grep -q "loaded successfully"; then
      break
    fi
    sleep 0.5
    waited=$((waited + 1))
  done
  sleep 2.0
}

snap_spatial() {
  local out_path="$1"
  pico-cli capture screenshot -d "$DEVICE" --spatial --size 1920x1080 -o "$out_path" --replace
}

snap_pose() {
  local out_path="$1"
  local pose_text="$2"
  pico-cli capture screenshot -d "$DEVICE" --text "$pose_text" -o "$out_path" --replace
}

capture_water() {
  launch_mode "lookdev_water"
  snap_pose "$OUT_LOOKDEV/01_water_surface.png" "look up 34 degrees"
  pico-cli camera reset -d "$DEVICE" >/dev/null 2>&1 || true
}

capture_sand() {
  launch_mode "lookdev_sand_off"
  snap_pose "$OUT_LOOKDEV/02_sand_caustics_off.png" "look down 28 degrees"
  pico-cli camera reset -d "$DEVICE" >/dev/null 2>&1 || true

  launch_mode "lookdev_sand_on"
  snap_pose "$OUT_LOOKDEV/03_sand_caustics_on.png" "look down 28 degrees"
  pico-cli camera reset -d "$DEVICE" >/dev/null 2>&1 || true
}

capture_seagrass() {
  launch_mode "lookdev_seagrass"
  # 100% locked neutral camera across ALL 3 frames (t0, t1, t2 spaced ~1.6s apart -> full FlowField sway arc!)
  snap_spatial "$OUT_LOOKDEV/04a_seagrass_front_side_t0.png"
  sleep 1.1
  snap_spatial "$OUT_LOOKDEV/04b_seagrass_motion_t1.png"
  sleep 1.1
  snap_spatial "$OUT_LOOKDEV/04c_seagrass_motion_t2.png"
}

capture_rock() {
  launch_mode "lookdev_rock"
  snap_pose "$OUT_LOOKDEV/05_rock_closeup.png" "look down 16 degrees"
  pico-cli camera reset -d "$DEVICE" >/dev/null 2>&1 || true
}

capture_fish() {
  launch_mode "lookdev_fish"
  # swimFreq=2.15 (half-period 1.46s); 0.65s sleep + ~0.75s capture = ~1.40s step -> exact OPPOSITE left/right S-curves!
  snap_spatial "$OUT_LOOKDEV/06a_fish_closeup_t0.png"
  sleep 0.65
  snap_spatial "$OUT_LOOKDEV/06b_fish_motion_t1.png"
  sleep 0.65
  snap_spatial "$OUT_LOOKDEV/06c_fish_motion_t2.png"
}

capture_jellyfish() {
  launch_mode "lookdev_jellyfish"
  # 3.8s pulse cycle -> ~1.1s spacing cleanly spans relaxed -> contracting -> peak squeeze + trailing whip!
  snap_spatial "$OUT_LOOKDEV/07a_jellyfish_closeup_t0.png"
  sleep 0.55
  snap_spatial "$OUT_LOOKDEV/07b_jellyfish_pulse_t1.png"
  sleep 0.55
  snap_spatial "$OUT_LOOKDEV/07c_jellyfish_pulse_t2.png"
}

capture_full() {
  launch_mode "v3_full"
  snap_spatial "$OUT_FINAL/08a_v3_full_front.png"
  sleep 1.0
  snap_spatial "$OUT_FINAL/08b_v3_full_front_motion.png"
  snap_pose "$OUT_FINAL/08c_v3_full_up.png" "look up 28 degrees"
  pico-cli camera reset -d "$DEVICE" >/dev/null 2>&1 || true
  snap_pose "$OUT_FINAL/08d_v3_full_down.png" "look down 24 degrees"
  pico-cli camera reset -d "$DEVICE" >/dev/null 2>&1 || true
}

TARGET="${1:-lookdev}"
case "$TARGET" in
  water) capture_water ;;
  sand) capture_sand ;;
  seagrass) capture_seagrass ;;
  rock) capture_rock ;;
  fish) capture_fish ;;
  jellyfish) capture_jellyfish ;;
  lookdev)
    capture_water
    capture_sand
    capture_seagrass
    capture_rock
    capture_fish
    capture_jellyfish
    ;;
  full) capture_full ;;
  all)
    capture_water
    capture_sand
    capture_seagrass
    capture_rock
    capture_fish
    capture_jellyfish
    capture_full
    ;;
  *)
    echo "Unknown target: $TARGET" >&2
    exit 1
    ;;
esac

echo "=== CAPTURE COMPLETE ($TARGET) ==="
ls -lh "$OUT_LOOKDEV" "$OUT_FINAL" 2>/dev/null || true
