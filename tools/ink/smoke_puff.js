// MMMO の煙(Ink Studio の場面。tools/gen_ink_smoke.py が焼く): 1 回の破裂が膨らんで上り、影の色へ沈んで消える。
// 地面なし。色 0 = 背景(焼いた後に透明にする)、1〜5 = 煙(光の当たる側 → 影)。色は gen_ink_smoke.py が属性の色へ塗り替える。
module.exports = ({ makeBuilder, makeSculpt, KIT: K }) => ({
  id: 'mmmo-smoke-puff',
  name: 'MMMO smoke puff',
  seed: 7,
  build(seed) {
    const B = makeBuilder(seed, [0x000000, 0xff0000, 0xcc0000, 0x990000, 0x660000, 0x330000]);
    const S = K.sculpt(makeSculpt(B));
    S.ball([0, -30, 0], 0.2, { r: [5] }, { res: 0.2 });   // 画面の外の点(何も無い場面は焼けない)
    S.bake();
    const pool = K.pool(B, 200);
    const W = B.finish({ cam: { target: [0, 1.4, 0], dist: 5.6, pitch: 0.12, yaw: 0.5 }, detail: 22, dither: 0.2, radius: 4 });
    const st = K.stage(W);
    const smoke = st.add(K.smoke(st, pool, { at: [0, 0.3, 0], ramp: [1, 2, 3, 4, 5], rate: 0, life: 1.3, size: [0.1, 0.42], a: 0.85, shadow: 2.4, rise: 1.6,
      cell: 0.3, flow: K.flow.curl(1.6, 1.4) }));
    let fired = false;
    st.add({ update(dt, t) { if (!fired && t >= 0.02) { fired = true; smoke.burst([0, 0.5, 0], 34); } } });
    return W;
  }
});
