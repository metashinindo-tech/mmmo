#!/bin/bash
# 浮き島の連なりの格子を作って絵と歩けるかの確認を出す(tools/preview/ash_isles_*.png)。ゲームを起動しない。
set -e
cd "$(dirname "$0")"
OUT=../preview; mkdir -p "$OUT" /tmp/ash_cls
javac -d /tmp/ash_cls stub/com/mmmo/world/DungeonLayout.java ../../src/main/java/com/mmmo/world/ColossusShape.java ../../src/main/java/com/mmmo/world/Architecture.java ../../src/main/java/com/mmmo/world/DescentLedge.java ../../src/main/java/com/mmmo/world/AshShape.java DumpAsh.java 2>&1 | grep -v JAVA_TOOL || true
java -cp /tmp/ash_cls DumpAsh /tmp/ash_grid.bin /tmp/ash_steps.txt 2>&1 | grep -v JAVA_TOOL
export SHAPE_JAVA=../../src/main/java/com/mmmo/world/AshShape.java BELOW=10 START=0,1,62
export GOALS="${GOALS:-hall0:2,1,32;hall1:18,31,-28;hall2:-26,61,16;hall3:34,91,0;arena:-28,119,-16;reward:-50,119,-16}"
for v in ${VIEWS:-se sw ne nw}; do python3 render.py /tmp/ash_grid.bin "$OUT/ash_isles_$v.png" $v 4; done
python3 check.py /tmp/ash_grid.bin
