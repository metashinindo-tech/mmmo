import com.mmmo.world.WaterfallShape;

/** 凍った大滝の格子を書き出す(SHAPE_JAVA=…/WaterfallShape.java で render.py・check.py に渡す)。配布 jar には入らない。 */
public class DumpWaterfall {
    public static void main(String[] args) throws Exception {
        long t0 = System.currentTimeMillis();
        short[] g = WaterfallShape.grid();
        System.out.println("built in " + (System.currentTimeMillis() - t0) + " ms");
        for (WaterfallShape.Room r : WaterfallShape.ROOMS) System.out.println(r);
        for (WaterfallShape.Door d : WaterfallShape.DOORS) System.out.println(d);
        for (WaterfallShape.Checkpoint c : WaterfallShape.CHECKPOINTS) System.out.println(c);
        try (java.io.DataOutputStream out = new java.io.DataOutputStream(new java.io.BufferedOutputStream(new java.io.FileOutputStream(args[0])))) {
            out.writeInt(WaterfallShape.SX);
            out.writeInt(WaterfallShape.SZ);
            out.writeInt(WaterfallShape.NY);
            for (short s : g) out.writeShort(s);
        }
        if (args.length > 1) try (java.io.PrintWriter w = new java.io.PrintWriter(args[1])) {
            for (WaterfallShape.Step st : WaterfallShape.STEPS) w.println(st.segment() + " " + st.u() + " " + st.y() + " " + st.v() + " " + st.facing());
        }
    }
}
