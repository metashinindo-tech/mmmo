package com.mmmo.ui;

import com.mmmo.skillboard.BoardDef;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * スキルボードの画面の計算(サーバーでも試せる純関数。docs/notes/p4-skill-board-look.md)。
 * 霧 = 取ったマスから何歩か(開いた輪の中だけを通る)。道 = 取ったマスから目当てまでの一番近い道(取ったマスは含めない)。
 */
public final class BoardView {

    /** 遠いとみなす歩数(これより遠いステータスは小さな点にする)。 */
    public static final int FOG_STEPS = 3;
    /** 霧で届かないマスの歩数。 */
    public static final int UNREACHED = Integer.MAX_VALUE;

    private BoardView() {}

    /** 盤の中心からの距離(六角)。 */
    public static int dist(int q, int r) {
        return (Math.abs(q) + Math.abs(r) + Math.abs(q + r)) / 2;
    }

    /** 画面の上の場所(先の尖った六角。1 マス = 1)。 */
    public static double x(int q, int r) {
        return Math.sqrt(3) * (q + r / 2.0);
    }

    public static double y(int q, int r) {
        return 1.5 * r;
    }

    /** 区画の番号(0 = 上 = 騎士、時計回り。中心は -1)。tools/gen_skill_board.py の sector と同じ。 */
    public static int sector(int q, int r) {
        if (q == 0 && r == 0) return -1;
        double ang = Math.toDegrees(Math.atan2(y(q, r), x(q, r)));
        double v = (ang + 90) / 60, f = Math.floor(v);
        if (Math.abs(v - f - 0.5) < 1e-6) return Math.floorMod((int) f + dist(q, r) % 2, 6);   // 境の線の上のマスは距離の偶奇で左右へ(片側に寄らないように)
        return Math.floorMod((int) Math.floor(v + 0.5), 6);
    }

    /** 取ったマスからの歩数(開いた輪の中だけを通る。取ったマスは 0。届かない = UNREACHED)。 */
    public static Map<String, Integer> steps(BoardDef board, Collection<String> taken, int openRing) {
        Map<String, Integer> out = new HashMap<>();
        ArrayDeque<BoardDef.Node> queue = new ArrayDeque<>();
        for (String id : taken) {
            BoardDef.Node n = board.node(id);
            if (n != null) {
                out.put(id, 0);
                queue.add(n);
            }
        }
        while (!queue.isEmpty()) {
            BoardDef.Node n = queue.poll();
            int d = out.get(n.id());
            for (BoardDef.Node m : board.neighbors(n)) {
                if (m.ring() > openRing || out.containsKey(m.id())) continue;
                out.put(m.id(), d + 1);
                queue.add(m);
            }
        }
        return out;
    }

    /** 取ったマスから target までの一番近い道(取ったマスを含めず、target を含む。届かない・取ってあれば空)。 */
    public static List<BoardDef.Node> route(BoardDef board, Set<String> taken, int openRing, String target) {
        BoardDef.Node goal = board.node(target);
        if (goal == null || taken.contains(target) || goal.ring() > openRing) return List.of();
        Map<String, String> from = new HashMap<>();
        ArrayDeque<BoardDef.Node> queue = new ArrayDeque<>();
        for (String id : taken) {
            BoardDef.Node n = board.node(id);
            if (n != null) {
                from.put(id, "");
                queue.add(n);
            }
        }
        while (!queue.isEmpty()) {
            BoardDef.Node n = queue.poll();
            if (n.id().equals(target)) break;
            for (BoardDef.Node m : board.neighbors(n)) {
                if (m.ring() > openRing || from.containsKey(m.id())) continue;
                from.put(m.id(), n.id());
                queue.add(m);
            }
        }
        if (!from.containsKey(target)) return List.of();
        List<BoardDef.Node> out = new ArrayList<>();
        for (String id = target; !id.isEmpty() && !taken.contains(id); id = from.get(id)) out.add(board.node(id));
        Collections.reverse(out);
        return out;
    }

    /**
     * 取ったマスを結ぶ線(子 → 親。根は "")。隣どうしを全部結ぶと網の目になって道が見えないので、枝の形にする(星図の線。2026-12-23)。
     * prev = 前の線: 残せる枝はそのまま残し、新しく取ったマスだけを一番近い枝へ足す(取るたびに線が組み変わらない)。
     */
    public static Map<String, String> tree(BoardDef board, Collection<String> taken, String root, Map<String, String> prev) {
        Set<String> own = new java.util.TreeSet<>();
        for (String id : taken) if (board.node(id) != null) own.add(id);
        Map<String, String> out = new java.util.LinkedHashMap<>();
        if (own.contains(root)) out.put(root, "");
        for (boolean grew = true; grew; ) {   // 前の枝のうち、根まで繋がる物
            grew = false;
            for (Map.Entry<String, String> e : prev.entrySet()) {
                if (out.containsKey(e.getKey()) || !own.contains(e.getKey()) || !out.containsKey(e.getValue())) continue;
                out.put(e.getKey(), e.getValue());
                grew = true;
            }
        }
        Map<String, Integer> depth = depths(out);
        ArrayDeque<String> queue = new ArrayDeque<>(out.keySet().stream().sorted(java.util.Comparator.comparingInt(depth::get)).toList());
        while (out.size() < own.size()) {
            if (queue.isEmpty()) {   // 根から離れた塊(ふつうは無い)
                for (String id : own) if (!out.containsKey(id)) {
                    out.put(id, "");
                    queue.add(id);
                    break;
                }
            }
            String id = queue.poll();
            for (BoardDef.Node m : board.neighbors(board.node(id))) {
                if (!own.contains(m.id()) || out.containsKey(m.id())) continue;
                out.put(m.id(), id);
                queue.add(m.id());
            }
        }
        return out;
    }

    /** 線の根からの深さ(根 = 0)。 */
    public static Map<String, Integer> depths(Map<String, String> tree) {
        Map<String, Integer> out = new HashMap<>();
        for (String id : tree.keySet()) {
            int d = 0;
            for (String p = tree.get(id); p != null && !p.isEmpty(); p = tree.get(p)) d++;
            out.put(id, d);
        }
        return out;
    }

    /** 道の値段: {レベルの点, 強化石}。 */
    public static int[] cost(List<BoardDef.Node> route) {
        int points = 0, stones = 0;
        for (BoardDef.Node n : route) {
            points += BoardDef.points(n);   // 魂石のマスにも点(2026-12-08)
            if (BoardDef.stoneKind(n.kind())) stones += n.cost();
        }
        return new int[] {points, stones};
    }

    /** 取ったステータスのマスの合計(ステータスの名前 → マスの数)。 */
    public static Map<String, Integer> statTotals(BoardDef board, Collection<String> taken) {
        Map<String, Integer> out = new java.util.LinkedHashMap<>();
        for (String id : taken) {
            BoardDef.Node n = board.node(id);
            if (n != null && BoardDef.STAT.equals(n.kind())) out.merge(n.value(), 1, Integer::sum);
        }
        return out;
    }
}
