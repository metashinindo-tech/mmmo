#!/bin/bash
# 千年樹の洞の格子を作って絵と歩けるかの確認を出す(tools/preview/tree_hollow_*.png)。ゲームを起動しない。
set -e
cd "$(dirname "$0")"
OUT=../preview; mkdir -p "$OUT" /tmp/tree_cls
javac -d /tmp/tree_cls stub/com/mmmo/world/DungeonLayout.java ../../src/main/java/com/mmmo/world/ColossusShape.java ../../src/main/java/com/mmmo/world/Architecture.java ../../src/main/java/com/mmmo/world/DescentLedge.java ../../src/main/java/com/mmmo/world/TreeShape.java DumpTree.java 2>&1 | grep -v JAVA_TOOL || true
java -cp /tmp/tree_cls DumpTree /tmp/tree_grid.bin /tmp/tree_steps.txt 2>&1 | grep -v JAVA_TOOL
export SHAPE_JAVA=../../src/main/java/com/mmmo/world/TreeShape.java BELOW=8 START=8,1,33
export GOALS="${GOALS:-hall0:2,1,0;hall1:2,31,1;hall2:2,61,3;hall3:2,91,3;arena:0,119,4;reward:0,119,-13}"
for v in ${VIEWS:-se sw ne nw}; do python3 render.py /tmp/tree_grid.bin "$OUT/tree_hollow_$v.png" $v 4; done
python3 check.py /tmp/tree_grid.bin
