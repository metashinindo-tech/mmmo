#!/bin/bash
# 巨像の格子を作って絵と歩けるかの確認を出す(tools/preview/colossus_*.png)。ゲームを起動しない。
set -e
cd "$(dirname "$0")"
OUT=../preview; mkdir -p "$OUT" /tmp/colossus_cls
javac -d /tmp/colossus_cls stub/com/mmmo/world/DungeonLayout.java ../../src/main/java/com/mmmo/world/ColossusShape.java ../../src/main/java/com/mmmo/world/Architecture.java ../../src/main/java/com/mmmo/world/DescentLedge.java Dump.java 2>&1 | grep -v JAVA_TOOL || true
java -cp /tmp/colossus_cls Dump /tmp/colossus_grid.bin /tmp/colossus_steps.txt 2>&1 | grep -v JAVA_TOOL
for v in se sw ne nw; do python3 render.py /tmp/colossus_grid.bin "$OUT/colossus_$v.png" $v 4; done
python3 elev.py /tmp/colossus_grid.bin "$OUT/colossus_elev.png" 4
python3 check.py /tmp/colossus_grid.bin
