#!/bin/bash
# per theme: ball rolling + spinning down the lane into a strike, with sound -> review/spin_<theme>.mp4
set -e
cd "$(dirname "$0")/.."
export W=1280 H=720 FPS=30 SPINCAM=1 TX=-0.45 TA=-0.5 TS=8.6 TR=300 TAX=50 FRS=1.3
for t in night light sadu; do
  THEME=$t ./build/bowl video review/v/spin_$t 2>/dev/null
  python3 tools/audio.py review/v/spin_$t
  ffmpeg -loglevel error -y -i review/v/spin_$t.mp4 -i review/v/spin_$t.wav -map 0:v -map 1:a -c:v copy -c:a aac -b:a 160k -shortest -movflags +faststart review/spin_$t.mp4
done
