import com.mmmo.world.BonesShape;

/** 巨獣の骸の格子を書き出す(SHAPE_JAVA=…/BonesShape.java で render.py・check.py に渡す)。配布 jar には入らない。 */
public class DumpBones {
    public static void main(String[] args) throws Exception {
        long t0 = System.currentTimeMillis();
        short[] g = BonesShape.grid();
        System.out.println("built in " + (System.currentTimeMillis() - t0) + " ms");
        for (BonesShape.Room r : BonesShape.ROOMS) System.out.println(r);
        for (BonesShape.Door d : BonesShape.DOORS) System.out.println(d);
        for (BonesShape.Checkpoint c : BonesShape.CHECKPOINTS) System.out.println(c);
        try (java.io.DataOutputStream out = new java.io.DataOutputStream(new java.io.BufferedOutputStream(new java.io.FileOutputStream(args[0])))) {
            out.writeInt(BonesShape.SX);
            out.writeInt(BonesShape.SZ);
            out.writeInt(BonesShape.NY);
            for (short s : g) out.writeShort(s);
        }
        if (args.length > 1) try (java.io.PrintWriter w = new java.io.PrintWriter(args[1])) {
            for (BonesShape.Step st : BonesShape.STEPS) w.println(st.segment() + " " + st.u() + " " + st.y() + " " + st.v() + " " + st.facing());
        }
    }
}
