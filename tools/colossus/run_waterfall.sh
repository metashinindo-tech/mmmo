#!/bin/bash
# 凍った大滝の格子を作って絵と歩けるかの確認を出す(tools/preview/frozen_falls_*.png)。ゲームを起動しない。
set -e
cd "$(dirname "$0")"
OUT=../preview; mkdir -p "$OUT" /tmp/falls_cls
javac -d /tmp/falls_cls stub/com/mmmo/world/DungeonLayout.java ../../src/main/java/com/mmmo/world/ColossusShape.java ../../src/main/java/com/mmmo/world/Architecture.java ../../src/main/java/com/mmmo/world/DescentLedge.java ../../src/main/java/com/mmmo/world/WaterfallShape.java DumpWaterfall.java 2>&1 | grep -v JAVA_TOOL || true
java -cp /tmp/falls_cls DumpWaterfall /tmp/falls_grid.bin /tmp/falls_steps.txt 2>&1 | grep -v JAVA_TOOL
export SHAPE_JAVA=../../src/main/java/com/mmmo/world/WaterfallShape.java BELOW=6 START=8,1,25
export GOALS="hall0:2,1,13;hall1:2,31,3;hall2:2,61,-7;hall3:2,91,-17;arena:0,119,-24;reward:0,119,-41"
for v in se sw ne nw; do python3 render.py /tmp/falls_grid.bin "$OUT/frozen_falls_$v.png" $v 4; done
python3 check.py /tmp/falls_grid.bin
