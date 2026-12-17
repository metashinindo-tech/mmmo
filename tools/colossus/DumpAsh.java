import com.mmmo.world.AshShape;

/** 浮き島の連なりの格子を書き出す(SHAPE_JAVA=…/AshShape.java で render.py・check.py に渡す)。配布 jar には入らない。 */
public class DumpAsh {
    public static void main(String[] args) throws Exception {
        long t0 = System.currentTimeMillis();
        short[] g = AshShape.grid();
        System.out.println("built in " + (System.currentTimeMillis() - t0) + " ms");
        for (AshShape.Room r : AshShape.ROOMS) System.out.println(r);
        for (AshShape.Door d : AshShape.DOORS) System.out.println(d);
        for (AshShape.Checkpoint c : AshShape.CHECKPOINTS) System.out.println(c);
        try (java.io.DataOutputStream out = new java.io.DataOutputStream(new java.io.BufferedOutputStream(new java.io.FileOutputStream(args[0])))) {
            out.writeInt(AshShape.SX);
            out.writeInt(AshShape.SZ);
            out.writeInt(AshShape.NY);
            for (short s : g) out.writeShort(s);
        }
        if (args.length > 1) try (java.io.PrintWriter w = new java.io.PrintWriter(args[1])) {
            for (AshShape.Step st : AshShape.STEPS) w.println(st.segment() + " " + st.u() + " " + st.y() + " " + st.v() + " " + st.facing());
        }
    }
}
