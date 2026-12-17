package com.mmmo.skillboard;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 本人のスキルボード(キャラごと。playerclass/Characters が枠へしまう)。
 * version: 0 = まだ盤へ移していない(前の振り分けの点を返す前)、1 = 盤。taken = 取ったマスの id。stones = 払った強化石の合計(振り直しで返す)。
 * paid = 払ったレイドボスの魂石(ボスの id → 数。振り直しで返す。2026-12-07)。
 * points = 魂石のマス(パッシブ・ゲームチェンジャー・専用強化)に払ったレベルの点(ステータスに振らない分。振り直しで 0 に戻る = 返る。2026-12-08)。
 * beast = ゲームチェンジャー「獣の血」で選んだ獣(desaria/morph/MorphKind の id。空 = まだ。振り直しで空。2026-12-08)。
 */
public record BoardLog(int version, List<String> taken, int stones, Map<String, Integer> paid, int points, String beast) {

    public static final int VERSION = 3;   // 2: 盤を作り直した(半径 16。2026-12-07。1 の盤は空にして全部返す)。3: 生成元から作り直した(2026-12-08。1・2 の盤は空にして全部返す)
    public static final BoardLog NEW = new BoardLog(0, List.of(), 0, Map.of(), 0, "");

    public BoardLog(int version, List<String> taken, int stones) {
        this(version, taken, stones, Map.of(), 0);
    }

    public BoardLog(int version, List<String> taken, int stones, Map<String, Integer> paid) {
        this(version, taken, stones, paid, 0);
    }

    public BoardLog(int version, List<String> taken, int stones, Map<String, Integer> paid, int points) {
        this(version, taken, stones, paid, points, "");
    }

    public static final Codec<BoardLog> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("version", 0).forGetter(BoardLog::version),
            Codec.STRING.listOf().optionalFieldOf("taken", List.of()).forGetter(BoardLog::taken),
            Codec.INT.optionalFieldOf("stones", 0).forGetter(BoardLog::stones),
            Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("paid", Map.of()).forGetter(BoardLog::paid),
            Codec.INT.optionalFieldOf("points", 0).forGetter(BoardLog::points),
            Codec.STRING.optionalFieldOf("beast", "").forGetter(BoardLog::beast)
    ).apply(i, BoardLog::new));

    public boolean has(String id) {
        return taken.contains(id);
    }

    public BoardLog with(String id, int stoneCost) {
        if (has(id)) return this;
        List<String> t = new ArrayList<>(taken);
        t.add(id);
        return new BoardLog(VERSION, List.copyOf(t), stones + Math.max(0, stoneCost), paid, points, beast);
    }

    /** 魂石で払って取る(lord = ボスの id)。 */
    public BoardLog withLord(String id, String lord, int cost) {
        if (has(id)) return this;
        List<String> t = new ArrayList<>(taken);
        t.add(id);
        Map<String, Integer> m = new java.util.HashMap<>(paid);
        m.merge(lord, Math.max(0, cost), Integer::sum);
        return new BoardLog(VERSION, List.copyOf(t), stones, Map.copyOf(m), points, beast);
    }

    /** 出発点だけ残して空にする(払った強化石と魂石は 0 に戻す)。 */
    public BoardLog cleared(String start) {
        return new BoardLog(VERSION, start == null ? List.of() : List.of(start), 0, Map.of(), 0);
    }

    /** レベルの点を n 払った後。 */
    public BoardLog withPoints(int n) {
        return new BoardLog(version, taken, stones, paid, points + Math.max(0, n), beast);
    }

    /** 獣の血で選んだ獣を覚えた後。 */
    public BoardLog withBeast(String id) {
        return new BoardLog(version, taken, stones, paid, points, id);
    }
}
