#!/bin/bash
# per theme: venue tour + strike (with sound) -> review/bowling_<theme>.mp4
set -e
cd "$(dirname "$0")/.."
export W=1280 H=720 FPS=30
for t in light sadu; do THEME=$t TX=-0.45 TA=-0.5 TS=8.6 TR=300 TAX=50 FRS=1.3 ./build/bowl video review/v/strike_$t 2>/dev/null; done
cp review/v/strike.mp4 review/v/strike_night.mp4
for t in night light sadu; do
  ffmpeg -loglevel error -y -i review/v/tour_$t.mp4 -f lavfi -t 10 -i anullsrc=r=48000:cl=stereo \
    -i review/v/strike_$t.mp4 -i review/v/strike.wav -filter_complex \
    "[0:v][1:a][2:v][3:a]concat=n=2:v=1:a=1[v][a]" -map "[v]" -map "[a]" \
    -c:v libx264 -crf 20 -preset medium -pix_fmt yuv420p -c:a aac -b:a 160k -movflags +faststart review/bowling_$t.mp4
done
