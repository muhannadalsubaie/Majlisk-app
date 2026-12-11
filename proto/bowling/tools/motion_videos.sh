#!/bin/bash
# per theme: phone-motion throw (tilt to aim, swing to throw) -> review/motion_<theme>.mp4
set -e
cd "$(dirname "$0")/.."
export W=1280 H=720 FPS=30 SPINCAM=1 MOTION=1 FRS=1.3
export FONTS=${FONTS:-/tmp/claude-0/-home-user/aa9c3bf8-0dbe-5b98-93dc-1bab84a8361e/scratchpad/fonts}
for t in night light sadu; do
  o=review/v/motion_$t
  THEME=$t ./build/bowl video $o 2>&1 | grep -E "motion|sim:"
  python3 tools/audio.py $o
  rm -rf $o.overlay; python3 tools/phone_overlay.py $o $FPS $W $H
  ffmpeg -loglevel error -y -i $o.mp4 -framerate $FPS -i $o.overlay/%05d.png -i $o.wav \
    -filter_complex "[0:v][1:v]overlay=eof_action=pass[v]" -map "[v]" -map 2:a \
    -c:v libx264 -crf 19 -preset medium -pix_fmt yuv420p -c:a aac -b:a 160k -shortest -movflags +faststart review/motion_$t.mp4
done
