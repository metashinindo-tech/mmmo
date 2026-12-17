import com.mmmo.world.TreeShape;

/** 千年樹の洞の格子を書き出す(SHAPE_JAVA=…/TreeShape.java で render.py・check.py に渡す)。配布 jar には入らない。 */
public class DumpTree {
    public static void main(String[] args) throws Exception {
        long t0 = System.currentTimeMillis();
        short[] g = TreeShape.grid();
        System.out.println("built in " + (System.currentTimeMillis() - t0) + " ms");
        for (TreeShape.Room r : TreeShape.ROOMS) System.out.println(r);
        for (TreeShape.Door d : TreeShape.DOORS) System.out.println(d);
        for (TreeShape.Checkpoint c : TreeShape.CHECKPOINTS) System.out.println(c);
        try (java.io.DataOutputStream out = new java.io.DataOutputStream(new java.io.BufferedOutputStream(new java.io.FileOutputStream(args[0])))) {
            out.writeInt(TreeShape.SX);
            out.writeInt(TreeShape.SZ);
            out.writeInt(TreeShape.NY);
            for (short s : g) out.writeShort(s);
        }
        if (args.length > 1) try (java.io.PrintWriter w = new java.io.PrintWriter(args[1])) {
            for (TreeShape.Step st : TreeShape.STEPS) w.println(st.segment() + " " + st.u() + " " + st.y() + " " + st.v() + " " + st.facing() + " " + st.vine());
        }
    }
}
