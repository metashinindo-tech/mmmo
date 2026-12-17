package com.mmmo.skillboard;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jetbrains.annotations.Nullable;

/**
 * スキルボードの盤(data/mmmo/rpg/skill_board/board.json。tools/gen_skill_board.py が書く。docs/notes/p4-skill-board.md)。
 * 六角の盤を軸座標 (q, r) で持つ。隣 = 六角の 6 方向。
 */
public record BoardDef(int radius, List<Node> nodes) {

    public static final String STAT = "stat", PASSIVE = "passive", KEYSTONE = "keystone", START = "start", PATH = "path";
    /** 固有の筋のマス(value = 職|スキル|部品。UniqueLines。2026-12-07)。 */
    public static final String UNIQUE = "unique";

    /**
     * 魂石で払うマスにも要るレベルの点(依頼者 2026-12-08「パッシブとかゲームチェンジャーにもステータスポイント要求して」→ 案のまま):
     * パッシブ 内 1・中 2・外 3、ゲームチェンジャー 中 5・外 10、専用強化はゲームチェンジャーと同じ(内の輪は私の判断で 3)。並びは輪(0 = 中心)。
     */
    public static final int[] PASSIVE_POINTS = {0, 1, 2, 3}, KEYSTONE_POINTS = {0, 5, 5, 10}, UNIQUE_POINTS = {0, 3, 5, 10};

    /** マスを取るのに要るレベルの点(ステータスは cost、魂石のマスは上の表)。 */
    public static int points(Node n) {
        int ring = Math.max(0, Math.min(3, n.ring()));
        return switch (n.kind()) {
            case STAT -> n.cost();
            case PASSIVE -> PASSIVE_POINTS[ring];
            case KEYSTONE -> KEYSTONE_POINTS[ring];
            case UNIQUE -> UNIQUE_POINTS[ring];
            default -> 0;
        };
    }

    /** 魂石(か強化石)で払うマスか。 */
    public static boolean stoneKind(String kind) {
        return PASSIVE.equals(kind) || KEYSTONE.equals(kind) || UNIQUE.equals(kind);
    }

    /**
     * マス。kind = stat(value = ステータスの名前 str・int・dex・def・agi。cost = レベルの点)・passive(value = パッシブの id。cost = 強化石)・
     * keystone(value = ゲームチェンジャーの id。cost = 強化石)・start(value = 職の id。0)・path(0)。ring = 0 中心・1 内・2 中・3 外。
     * stone = パッシブとゲームチェンジャーを取るのに払うレイドボスの魂石(ボスの id。LordStones。2026-12-07。空 = 強化石)。
     */
    public record Node(String id, int q, int r, int ring, String kind, String value, int cost, String stone) {
        public static final Codec<Node> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Node::id),
                Codec.INT.fieldOf("q").forGetter(Node::q),
                Codec.INT.fieldOf("r").forGetter(Node::r),
                Codec.INT.optionalFieldOf("ring", 1).forGetter(Node::ring),
                Codec.STRING.fieldOf("kind").forGetter(Node::kind),
                Codec.STRING.optionalFieldOf("value", "").forGetter(Node::value),
                Codec.INT.optionalFieldOf("cost", 0).forGetter(Node::cost),
                Codec.STRING.optionalFieldOf("stone", "").forGetter(Node::stone)
        ).apply(i, Node::new));
    }

    public static final Codec<BoardDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("radius", 12).forGetter(BoardDef::radius),
            Node.CODEC.listOf().fieldOf("nodes").forGetter(BoardDef::nodes)
    ).apply(i, BoardDef::new));

    public static final BoardDef EMPTY = new BoardDef(0, List.of());

    /** 隣の 6 方向。 */
    public static final int[][] DIRS = {{1, 0}, {1, -1}, {0, -1}, {-1, 0}, {-1, 1}, {0, 1}};

    /** マスの索引(読み込んだ盤ごと。同じ物を指す間だけ使う: 同じかは参照で見る)。 */
    private static final Map<BoardDef, Map<String, Node>> INDEX = new java.util.IdentityHashMap<>();

    private Map<String, Node> index() {
        synchronized (INDEX) {
            return INDEX.computeIfAbsent(this, b -> {
                Map<String, Node> m = new HashMap<>();
                for (Node n : b.nodes) m.put(n.id(), n);
                return m;
            });
        }
    }

    @Nullable
    public Node node(String id) {
        return index().get(id);
    }

    public static String idOf(int q, int r) {
        return "n" + q + "_" + r;
    }

    /** 隣のマス(盤の外は含めない)。 */
    public List<Node> neighbors(Node n) {
        List<Node> out = new java.util.ArrayList<>(6);
        for (int[] d : DIRS) {
            Node m = node(idOf(n.q() + d[0], n.r() + d[1]));
            if (m != null) out.add(m);
        }
        return out;
    }

    /** その職の出発点(無ければ null)。 */
    @Nullable
    public Node start(String classId) {
        for (Node n : nodes) if (START.equals(n.kind()) && n.value().equals(classId)) return n;
        return null;
    }

    /** そのパッシブのマス(盤に無ければ null)。 */
    @Nullable
    public Node passive(String passiveId) {
        for (Node n : nodes) if (PASSIVE.equals(n.kind()) && n.value().equals(passiveId)) return n;
        return null;
    }
}
