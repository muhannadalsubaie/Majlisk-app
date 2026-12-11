#!/bin/bash
# usage: tools/shots.sh <theme> [ONLY filter]  -> review/<theme>/*.jpg + sheet.jpg
set -e
cd "$(dirname "$0")/.."
T=$1; mkdir -p review/$T
THEME=$T ONLY=${2:-1} W=${W:-960} H=${H:-540} ./build/bowl still review/$T 2>/dev/null
for f in review/$T/*.ppm; do ffmpeg -loglevel error -y -i $f -q:v 2 ${f%.ppm}.jpg; rm $f; done
python3 - "$T" <<'PY'
import sys,glob
from PIL import Image
t=sys.argv[1]
fs=[f for f in sorted(glob.glob(f'review/{t}/1*.jpg'))]
ims=[Image.open(f) for f in fs]
W,H=ims[0].size; c=Image.new('RGB',(W*2,H*((len(ims)+1)//2)))
for i,im in enumerate(ims): c.paste(im,((i%2)*W,(i//2)*H))
c.save(f'review/{t}_sheet.jpg',quality=88)
PY
