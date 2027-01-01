#!/bin/bash
# Canciones inventadas para probar la app en un Android virtual.
set -e
mkdir -p musica && cd musica
i=0
LRC=$'[00:01.00]Primera línea de prueba\n[00:04.00]Otra línea que es más larga para ver cómo se corta\n[00:08.00]Tercera\n[00:30.00]Cuarta línea\n[00:45.00]La última'
while IFS='|' read -r t a al g q c1 c2 ext bpm n y; do
  i=$((i+1)); f=$(printf %02d $i)
  T=(-metadata "title=$t" -metadata "artist=$a" -metadata "album=$al" -metadata "genre=$g" -metadata "date=$y" -metadata "track=$n")
  [ -n "$bpm" ] && T+=(-metadata "TBPM=$bpm" -metadata "BPM=$bpm")
  [ "$i" = 6 ] && T+=(-metadata "LYRICS=$LRC")
  ffmpeg -nostdin -v error -y -f lavfi -i "gradients=s=600x600:c0=$c1:c1=$c2:x0=80:y0=60:x1=520:y1=560:d=1" -frames:v 1 c.jpg
  if [ "$ext" = flac ]; then
    ffmpeg -nostdin -v error -y -f lavfi -i "sine=f=$((200+i*30)):d=65:r=96000" -i c.jpg -map 0 -map 1 -c:a flac -sample_fmt s32 -disposition:v attached_pic "${T[@]}" "$f.flac"
  elif [ "$c1" = black ]; then
    # Sin portada, sin BPM y con un bombo a 128: sirve para probar el análisis.
    ffmpeg -nostdin -v error -y -f lavfi -i "aevalsrc=0.8*sin(2*PI*55*mod(t\,60/128))*exp(-18*mod(t\,60/128)):s=44100:d=90" -b:a "$q" -id3v2_version 3 "${T[@]}" "$f.mp3"
  else
    ffmpeg -nostdin -v error -y -f lavfi -i "sine=f=$((200+i*30)):d=$((60+i))" -i c.jpg -map 0:a -map 1:v -c:v copy -b:a "$q" -id3v2_version 3 -disposition:v attached_pic "${T[@]}" "$f.mp3"
  fi
done <<'L'
Voltaje Lento|Nadir Uve|Placas|Dubstep|320k|0x3a1478|0xf05a3c|mp3|140|2/2|2025
Sierra Baja|Nadir Uve|Placas|Dubstep|320k|0x3a1478|0xf05a3c|mp3|138|1/2|2025
Ceniza Dulce|Mareal feat. Oda Kern|Fondo Azul|Electro|128k|0x0a3c6e|0x46c8d2|mp3|124|1/9|2024
Onda Partida Con Un Título Larguísimo Que No Cabe En La Pantalla|Mareal|Fondo Azul|Electro|320k|0x0a3c6e|0x46c8d2|mp3|126|2/9|2024
Kilómetro Cero|Tres Cables|Ruta|Bass|320k|0x781428|0xfab450|mp3|150|1/1|2023
Vidrio Negro|Oda Kern|Halo|Dubstep|320k|0x14503c|0xb4e678|flac|140|1/1|2025
Tierra Roja|Lumbre Sur|Bruma|House|96k|0xfff4e0|0xffffff|mp3|122|1/5|2022
Sin Portada|Irina Vals|Salitre|Electro|320k|black|black|mp3||1/1|2021
L
rm -f c.jpg
ffmpeg -nostdin -v error -y -f lavfi -i "sine=f=900:d=5" -b:a 128k -metadata title="Clip Corto" 90.mp3
ffmpeg -nostdin -v error -y -f lavfi -i "sine=f=300:d=61" -b:a 192k -metadata title="Recien Llegada" -metadata artist="Mareal" 99.mp3
# Artista real (solo el nombre) para probar foto y biografia, y una copia repetida.
ffmpeg -nostdin -v error -y -f lavfi -i "sine=f=350:d=62" -b:a 192k -metadata title="Tono De Prueba" -metadata artist="Björk" -metadata genre="Electro" 95.mp3
mkdir -p Extra; ffmpeg -nostdin -v error -y -f lavfi -i "sine=f=350:d=62" -b:a 320k -metadata title="Tono De Prueba (feat. Nadie)" -metadata artist="Björk" -metadata genre="Electro" Extra/96.mp3
# Un respaldo como los de la app web.
S=$(stat -c %s 05.mp3)
echo "{\"dx\":\"backup\",\"v\":1,\"pls\":{\"De La Web\":[\"05|$S\",\"no-esta|1\"]},\"trk\":[{\"k\":\"05|$S\",\"fav\":1}],\"st\":{\"p\":{\"05|$S\":12}},\"rc\":[]}" > respaldo.json
ls -la
