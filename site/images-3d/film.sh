#!/bin/sh
# Monte les images calculées par scene.py en film qui boucle, à 24 images par seconde.
#   sh film.sh <dossier des 84 images> <sortie.mp4>
# Les 12 dernières images se fondent dans les 12 premières ; les images manquantes sont interpolées.
set -eu
ffmpeg -y -loglevel error -framerate 12 -i "$1/%03d.png" -filter_complex "
[0]split=3[a][b][c];
[a]trim=start_frame=72:end_frame=84,setpts=PTS-STARTPTS[fin];
[b]trim=start_frame=0:end_frame=12,setpts=PTS-STARTPTS[debut];
[c]trim=start_frame=12:end_frame=72,setpts=PTS-STARTPTS[corps];
[fin][debut]blend=all_expr='A*(1-(N+0.5)/12)+B*(N+0.5)/12'[fondu];
[fondu][corps]concat=n=2,split[u][v];[u][v]concat=n=2,
minterpolate=fps=24:mi_mode=mci:mc_mode=aobmc:vsbmc=1:scd=none,trim=start=3:end=9,setpts=PTS-STARTPTS,format=yuv420p" \
  -c:v libx264 -preset slow -crf 23 -movflags +faststart -an "$2"
