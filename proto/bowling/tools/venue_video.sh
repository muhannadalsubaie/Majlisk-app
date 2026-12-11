#!/bin/bash
# venue tour (3 themes) + strike with sound -> review/venue_tour.mp4
set -e
cd "$(dirname "$0")/.."
export W=${W:-1280} H=${H:-720} FPS=30
for t in night light sadu; do THEME=$t TOURDUR=10 ./build/bowl tour review/v/tour_$t 2>/dev/null; done
THEME=night TX=-0.45 TA=-0.5 TS=8.6 TR=300 TAX=50 FRS=1.3 ./build/bowl video review/v/strike 2>/dev/null
python3 tools/audio.py review/v/strike
A="-f lavfi -t 10 -i anullsrc=r=48000:cl=stereo"
ffmpeg -loglevel error -y -i review/v/tour_night.mp4 $A -i review/v/tour_light.mp4 $A -i review/v/tour_sadu.mp4 $A \
  -i review/v/strike.mp4 -i review/v/strike.wav -filter_complex \
  "[0:v][1:a][2:v][3:a][4:v][5:a][6:v][7:a]concat=n=4:v=1:a=1[v][a]" -map "[v]" -map "[a]" \
  -c:v libx264 -crf 20 -preset medium -pix_fmt yuv420p -c:a aac -b:a 160k -movflags +faststart review/venue_tour.mp4
for t in night light sadu; do tools/shots.sh $t; done
