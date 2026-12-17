import com.mmmo.world.Architecture;
import com.mmmo.world.ColossusShape;

/** 巨像の格子を書き出す(tools/colossus/render.py・check.py 用)。配布 jar には入らない。使い方は tools/colossus/README。 */
public class Dump {
    public static void main(String[] args) throws Exception {
        long t0 = System.currentTimeMillis();
        short[] g = ColossusShape.grid();
        System.out.println("built in " + (System.currentTimeMillis() - t0) + " ms");
        for (Architecture.Room r : Architecture.ROOMS) System.out.println(r);
        for (Architecture.Door d : Architecture.DOORS) System.out.println(d);
        for (Architecture.Checkpoint c : Architecture.CHECKPOINTS) System.out.println(c);
        try (java.io.DataOutputStream out = new java.io.DataOutputStream(new java.io.BufferedOutputStream(new java.io.FileOutputStream(args[0])))) {
            out.writeInt(ColossusShape.SX);
            out.writeInt(ColossusShape.SZ);
            out.writeInt(ColossusShape.NY);
            for (short s : g) out.writeShort(s);
        }
        if (args.length > 1) try (java.io.PrintWriter w = new java.io.PrintWriter(args[1])) {
            for (Architecture.Step st : Architecture.STEPS) w.println(st.segment() + " " + st.u() + " " + st.y() + " " + st.v() + " " + st.facing());
        }
    }
}
