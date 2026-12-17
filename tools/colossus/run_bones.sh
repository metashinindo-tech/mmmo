#!/bin/bash
# 巨獣の骸の格子を作って絵と歩けるかの確認を出す(tools/preview/beast_bones_*.png)。ゲームを起動しない。
set -e
cd "$(dirname "$0")"
OUT=../preview; mkdir -p "$OUT" /tmp/bones_cls
javac -d /tmp/bones_cls stub/com/mmmo/world/DungeonLayout.java ../../src/main/java/com/mmmo/world/ColossusShape.java ../../src/main/java/com/mmmo/world/Architecture.java ../../src/main/java/com/mmmo/world/DescentLedge.java ../../src/main/java/com/mmmo/world/BonesShape.java DumpBones.java 2>&1 | grep -v JAVA_TOOL || true
java -cp /tmp/bones_cls DumpBones /tmp/bones_grid.bin /tmp/bones_steps.txt 2>&1 | grep -v JAVA_TOOL
export SHAPE_JAVA=../../src/main/java/com/mmmo/world/BonesShape.java BELOW=8 START=8,1,26
export GOALS="${GOALS:-hall0:2,1,-1;hall1:2,31,2;hall2:2,61,4;hall3:2,91,5;arena:0,119,5;reward:0,119,26}"
for v in ${VIEWS:-se sw ne nw}; do python3 render.py /tmp/bones_grid.bin "$OUT/beast_bones_$v.png" $v 4; done
python3 check.py /tmp/bones_grid.bin
