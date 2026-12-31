#!/bin/bash
# Canciones inventadas para probar la app en un Android virtual.
set -e
mkdir -p musica && cd musica
i=0
while IFS='|' read -r t a al g q c1 c2 ext; do
  i=$((i+1)); n=$(printf %02d $i)
  ffmpeg -nostdin -v error -y -f lavfi -i "gradients=s=600x600:c0=$c1:c1=$c2:x0=80:y0=60:x1=520:y1=560:d=1" -frames:v 1 c.jpg
  if [ "$ext" = flac ]; then
    ffmpeg -nostdin -v error -y -f lavfi -i "sine=f=$((200+i*30)):d=65:r=96000" -i c.jpg -map 0 -map 1 -c:a flac -sample_fmt s32 -disposition:v attached_pic -metadata "title=$t" -metadata "artist=$a" -metadata "album=$al" "$n.flac"
  elif [ "$c1" = black ]; then
    ffmpeg -nostdin -v error -y -f lavfi -i "sine=f=$((200+i*30)):d=70" -b:a "$q" -id3v2_version 3 -metadata "title=$t" -metadata "artist=$a" -metadata "album=$al" "$n.mp3"
  else
    ffmpeg -nostdin -v error -y -f lavfi -i "sine=f=$((200+i*30)):d=$((60+i))" -i c.jpg -map 0:a -map 1:v -c:v copy -b:a "$q" -id3v2_version 3 -disposition:v attached_pic -metadata "title=$t" -metadata "artist=$a" -metadata "album=$al" "$n.mp3"
  fi
done <<'L'
Voltaje Lento|Nadir Uve|Placas|Dubstep|320k|0x3a1478|0xf05a3c|mp3
Sierra Baja|Nadir Uve|Placas|Dubstep|320k|0x3a1478|0xf05a3c|mp3
Ceniza Dulce|Mareal|Fondo Azul|Electro|128k|0x0a3c6e|0x46c8d2|mp3
Onda Partida Con Un Título Larguísimo Que No Cabe En La Pantalla|Mareal|Fondo Azul|Electro|320k|0x0a3c6e|0x46c8d2|mp3
Kilómetro Cero|Tres Cables|Ruta|Bass|320k|0x781428|0xfab450|mp3
Vidrio Negro|Oda Kern|Halo|Dubstep|320k|0x14503c|0xb4e678|flac
Tierra Roja|Lumbre Sur|Bruma|House|96k|0xfff4e0|0xffffff|mp3
Sin Portada|Irina Vals|Salitre|Electro|320k|black|black|mp3
L
rm -f c.jpg
ffmpeg -nostdin -v error -y -f lavfi -i "sine=f=900:d=5" -b:a 128k -metadata title="Clip Corto" 90.mp3
ls -la
ffmpeg -nostdin -v error -y -f lavfi -i "sine=f=300:d=61" -b:a 192k -metadata title="Recien Llegada" -metadata artist="Mareal" 99.mp3
