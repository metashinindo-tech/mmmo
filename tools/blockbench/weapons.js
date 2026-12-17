// MMMO の武器の形(Blockbench の execute_script で流す。tools/gen_weapons.py の説明を参照)。
// 座標: 1 = 手持ちの絵の 1 画素(16 で 1 ブロック)。武器の軸は +Y(柄頭の端が y=0、先端が +Y)、刃の幅は X、厚みは Z。
// 素材の絵 weapons.png は 16 幅の列が 1 素材(gen_weapons.py の MATERIALS と同じ並び)。
(function () {
  // 素材の名前 → 列(make が素材の絵ごとに入れ替える。gen_weapons.py の MATERIALS、gen_bow.py の BOW_MATERIALS)
  const MAT = {steel: 0, darksteel: 1, brass: 2, leather: 3, walnut: 4, ash: 5, linen: 6, crystal: 7};
  const COL = 16;
  const TEX = () => Texture.all[0];

  function V(a, b) { return [a[0] - b[0], a[1] - b[1], a[2] - b[2]]; }
  function cross(a, b) { return [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]]; }
  function dot(a, b) { return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]; }
  function avg(ps) { const s = [0, 0, 0]; ps.forEach(p => { s[0] += p[0]; s[1] += p[1]; s[2] += p[2]; }); return s.map(x => x / ps.length); }

  // 輪を積んだ筒。rings: [{pts:[[x,y,z]..], v}]、segU: 輪の辺ごとの [u0,u1](列の中の 0..16)。
  // mat: 素材の名前か、辺の番号 → 素材の名前。caps: [始め, 終わり] に蓋をするか。面は外向き(輪の中心をつなぐ線から)
  function loft(name, rings, mat, segU, caps) {
    const m = new Mesh({name, vertices: {}});
    const tex = TEX();
    const X0 = j => window.MW.MAT[typeof mat === 'function' ? mat(j) : mat] * COL;
    const x0 = X0(0);
    const N = rings[0].pts.length;
    const keys = rings.map(r => m.addVertices(...r.pts));
    const centers = rings.map(r => avg(r.pts));
    // 画素の密度: 1 単位(手持ちの絵の 1 画素)に DENS 画素(マイクラの画素らしさを残す、依頼者の指示 2026-12-07)。
    // v は輪の中心の間の長さから。始めは渡された v を列の中(0..128)へ収め、端からはみ出さないように寄せる
    const DENS = 2;
    const VV = [0];
    for (let i = 1; i < rings.length; i++) VV.push(VV[i - 1] + Math.hypot(...V(centers[i], centers[i - 1])) * DENS);
    const total = VV[VV.length - 1];
    let v0 = ((Math.round(rings[0].v) % 128) + 128) % 128;
    if (v0 + total > 127.5) v0 = Math.max(0.5, 127.5 - total);
    for (let i = 0; i < VV.length; i++) VV[i] = Math.min(127.5, v0 + VV[i]);
    // u: 辺の長さ × DENS の幅だけ、渡された範囲の真ん中から取る(細い面は 1 画素の色の帯になる)
    const len = (a, b) => Math.hypot(...V(a, b));
    const narrow = (su, L) => {
      const c = (su[0] + su[1]) / 2, w = Math.min(Math.abs(su[1] - su[0]), Math.max(1, L * DENS)) / 2 * Math.sign(su[1] - su[0] || 1);
      return [Math.max(0, Math.min(16, c - w)), Math.max(0, Math.min(16, c + w))];
    };
    const faces = [];
    for (let i = 0; i < rings.length - 1; i++) {
      for (let j = 0; j < N; j++) {
        const j1 = (j + 1) % N;
        const vs = [keys[i][j], keys[i][j1], keys[i + 1][j1], keys[i + 1][j]];
        const L = (len(rings[i].pts[j1], rings[i].pts[j]) + len(rings[i + 1].pts[j1], rings[i + 1].pts[j])) / 2;
        const su = narrow(segU(j, i), L), xj = X0(j);
        const uv = {};
        uv[vs[0]] = [xj + su[0], VV[i]];
        uv[vs[1]] = [xj + su[1], VV[i]];
        uv[vs[2]] = [xj + su[1], VV[i + 1]];
        uv[vs[3]] = [xj + su[0], VV[i + 1]];
        const f = new MeshFace(m, {vertices: vs, uv, texture: tex.uuid});
        // 外向き: 面の中心 − 軸の上の点
        const pc = avg([rings[i].pts[j], rings[i].pts[j1], rings[i + 1].pts[j1], rings[i + 1].pts[j]]);
        const ac = avg([centers[i], centers[i + 1]]);
        const n = cross(V(rings[i].pts[j1], rings[i].pts[j]), V(rings[i + 1].pts[j], rings[i].pts[j]));
        faces.push([f, dot(n, V(pc, ac)) < 0]);
      }
    }
    (caps || [false, false]).forEach((on, e) => {
      if (!on) return;
      const i = e ? rings.length - 1 : 0;
      const c = centers[i];
      const out = V(c, centers[e ? i - 1 : 1]);
      const [ck] = m.addVertices(c);
      for (let j = 0; j < N; j++) {
        const j1 = (j + 1) % N;
        const vs = [keys[i][j], keys[i][j1], ck];
        const uv = {};
        const cv = Math.min(VV[i], 126.5);
        uv[vs[0]] = [x0 + 7, cv]; uv[vs[1]] = [x0 + 9, cv]; uv[ck] = [x0 + 8, cv + 1];
        const f = new MeshFace(m, {vertices: vs, uv, texture: tex.uuid});
        const n = cross(V(rings[i].pts[j1], rings[i].pts[j]), V(c, rings[i].pts[j]));
        faces.push([f, dot(n, out) < 0]);
      }
    });
    // Blockbench の面の向きは頂点の並びの逆回りなので、外向きになる並びに揃える
    faces.forEach(([f, flip]) => { m.addFaces(f); if (!flip) f.invert(); });
    m.init();
    return m;
  }

  // 軸 Y の輪(楕円、n 角)。rx: X 方向、rz: Z 方向
  function ringY(y, rx, rz, n, phase, cx, cz) {
    const pts = [];
    for (let k = 0; k < n; k++) {
      const a = (k + (phase || 0)) / n * Math.PI * 2;
      pts.push([(cx || 0) + Math.cos(a) * rx, y, (cz || 0) + Math.sin(a) * rz]);
    }
    return pts;
  }
  const around = n => j => [j / n * COL, (j + 1) / n * COL];

  // 回転体(柄・柄頭・石突き): prof = [[y, rx, rz?]..]、v は y に比例
  function lathe(name, mat, prof, n, vScale, caps, phase) {
    const rings = prof.map(p => ({pts: ringY(p[0], p[1], p[2] === undefined ? p[1] : p[2], n, phase), v: 4 + p[0] * vScale}));
    return loft(name, rings, mat, around(n), caps);
  }

  // 刃の断面(12 点): 刃先(±X)、刃の斜面、平地、樋。w 幅、t 半分の厚み、fd 樋の深さ、edgeOnly: 片刃(背が +X)
  function bladeRing(y, w, t, fd, back) {
    const h = w / 2, bev = w * 0.26, fw = w * 0.24;
    const e = 0.55;
    const R = [[h, 0], [h - bev, t * e], [fw, t], [0, t - fd], [-fw, t], [-h + bev, t * e],
      [-h, 0], [-h + bev, -t * e], [-fw, -t], [0, -t + fd], [fw, -t], [h - bev, -t * e]];
    if (back) { // 背(+X)は厚い峰
      R[0] = [h, 0]; R[1] = [h - 0.02, t * 0.85]; R[11] = [h - 0.02, -t * 0.85];
    }
    return R.map(p => [p[0], y, p[1]]);
  }
  // 刃の辺ごとの u: 刃先→斜面(明)、斜面→平地(基)、平地→樋(暗)
  const BLADE_U = [[0.5, 2.5], [6, 12], [13, 15.5], [15.5, 13], [12, 6], [2.5, 0.5], [0.5, 2.5], [6, 12], [13, 15.5], [15.5, 13], [12, 6], [2.5, 0.5]];

  // 刃: y0 から長さ L。width(s), thick(s), fuller(s) は s=0..1 の関数
  function blade(name, y0, L, width, thick, fuller, steps, back) {
    const rings = [];
    for (let i = 0; i <= steps; i++) {
      const s = i / steps;
      const y = y0 + L * s;
      rings.push({pts: bladeRing(y, Math.max(width(s), 0.02), Math.max(thick(s), 0.01), fuller(s), back), v: 2 + s * 124});
    }
    return loft(name, rings, 'steel', j => BLADE_U[j], [true, false]);
  }

  // 横木(鍔): X に沿って輪を積む。prof: [[x, h(Y), d(Z), dy]..]
  function crossbar(name, mat, yc, prof, n) {
    const rings = prof.map(p => {
      const pts = [];
      for (let k = 0; k < n; k++) {
        const a = (k + 0.5) / n * Math.PI * 2;
        pts.push([p[0], yc + (p[3] || 0) + Math.cos(a) * p[1] / 2, Math.sin(a) * p[2] / 2]);
      }
      return {pts, v: 64 + p[0] * 8};
    });
    return loft(name, rings, mat, around(n), [true, true]);
  }

  function group(name, parts) {
    const g = new Group({name}).init();
    parts.forEach(p => p.addTo(g));
    return g;
  }

  function clear() {
    Outliner.elements.slice().forEach(e => e.remove());
    Group.all.slice().forEach(g => g.remove());
  }

  // ------------------------------------------------------------------ 剣(長剣)。全長 20.3、鍔 y=6.0
  function sword() {
    clear();
    const parts = [];
    // 刃: 根元 1.8 → 先 0.78 で 1.4、そこから尖る。樋は 0.04..0.62
    parts.push(blade('blade', 6.25, 14.05,
      s => s < 0.78 ? 1.8 - 0.5 * s : 1.41 * Math.sqrt(Math.max(0, 1 - Math.pow((s - 0.78) / 0.22, 1.6))),
      s => 0.17 * (1 - 0.55 * s),
      s => (s > 0.04 && s < 0.62) ? 0.09 * Math.min(1, (s - 0.04) / 0.06, (0.62 - s) / 0.1) : 0,
      22));
    // 鍔: 両端が刃の側へ少し反り、端は丸く膨らむ
    const gp = [];
    for (let i = 0; i <= 16; i++) {
      const x = -2.9 + 5.8 * i / 16, a = Math.abs(x) / 2.9;
      const knob = a > 0.86 ? Math.sin((a - 0.86) / 0.14 * Math.PI) * 0.22 : 0;
      gp.push([x, 0.62 - 0.22 * a + knob, 0.9 - 0.38 * a + knob, 0.32 * a * a]);
    }
    parts.push(crossbar('guard', 'darksteel', 5.95, gp, 8));
    // 鍔の中央の飾り(真鍮の菱形、両面)
    parts.push(lathe('langet', 'brass', [[5.55, 0.01, 0.01], [5.7, 0.42, 0.56], [6.15, 0.5, 0.58], [6.75, 0.2, 0.3], [6.95, 0.01, 0.01]], 4, 10, [false, false], 0));
    // 握り: 革巻き、中ほどが少し太い
    const grip = [];
    for (let i = 0; i <= 8; i++) {
      const s = i / 8, y = 1.85 + 3.5 * s, sw = 1 + 0.13 * Math.sin(Math.PI * s);
      grip.push([y, 0.46 * sw, 0.39 * sw]);
    }
    parts.push(lathe('grip', 'leather', grip, 10, 14, [false, false], 0.5));
    // 口金(真鍮)
    parts.push(lathe('ferrule_top', 'brass', [[5.3, 0.5, 0.43], [5.38, 0.56, 0.49], [5.62, 0.56, 0.49], [5.72, 0.46, 0.4]], 10, 20, [false, true], 0.5));
    parts.push(lathe('ferrule_low', 'brass', [[1.55, 0.44, 0.38], [1.65, 0.54, 0.47], [1.9, 0.54, 0.47], [1.98, 0.48, 0.41]], 10, 20, [true, false], 0.5));
    // 柄頭: 栓の形(多面)、端に真鍮の鋲
    parts.push(lathe('pommel', 'darksteel', [[0.3, 0.32], [0.38, 0.6], [0.75, 0.9], [1.1, 0.82], [1.42, 0.5], [1.6, 0.36]], 8, 30, [true, true], 0.5));
    parts.push(lathe('peen', 'brass', [[0.0, 0.12], [0.08, 0.26], [0.32, 0.26]], 8, 30, [true, false], 0.5));
    group('sword', parts);
    Canvas.updateAll();
    return Mesh.all.length;
  }

  window.MW = {loft, lathe, blade, bladeRing, crossbar, ringY, group, clear, sword, MAT};
  return Object.keys(window.MW);
})();

// ------------------------------------------------------------------ 短剣・槍・杖(上の MW を使う。別に流す)
(function () {
  const {loft, lathe, blade, crossbar, ringY, group, clear} = MW;
  const done = parts => { Canvas.updateAll(); return parts.length; };

  // 短剣: 全長 17。菱形断面の細い両刃、小さな反りの鍔、胡桃の握りに真鍮の輪、円盤の柄頭
  MW.dagger = function () {
    clear();
    const parts = [];
    parts.push(blade('blade', 5.25, 11.75,
      s => s < 0.7 ? 1.5 - 0.55 * s : 1.115 * Math.sqrt(Math.max(0, 1 - Math.pow((s - 0.7) / 0.3, 1.5))),
      s => 0.2 * (1 - 0.6 * s), s => 0, 18));
    const gp = [];
    for (let i = 0; i <= 12; i++) {
      const x = -1.9 + 3.8 * i / 12, a = Math.abs(x) / 1.9;
      const knob = a > 0.82 ? Math.sin((a - 0.82) / 0.18 * Math.PI) * 0.18 : 0;
      gp.push([x, 0.5 - 0.15 * a + knob, 0.62 - 0.2 * a + knob, 0.45 * a * a]);
    }
    parts.push(crossbar('guard', 'darksteel', 4.95, gp, 8));
    const grip = [];
    for (let i = 0; i <= 8; i++) {
      const s = i / 8, y = 1.1 + 3.55 * s, sw = 1 + 0.16 * Math.sin(Math.PI * s);
      grip.push([y, 0.36 * sw, 0.31 * sw]);
    }
    parts.push(lathe('grip', 'walnut', grip, 8, 16, [false, false], 0.5));
    [1.9, 2.9, 3.9].forEach((y, i) => parts.push(lathe('band' + i, 'brass', [[y - 0.1, 0.39, 0.34], [y - 0.06, 0.45, 0.4], [y + 0.06, 0.45, 0.4], [y + 0.1, 0.39, 0.34]], 8, 20, [false, false], 0.5)));
    parts.push(lathe('ferrule', 'brass', [[4.45, 0.36, 0.31], [4.52, 0.44, 0.38], [4.72, 0.44, 0.38]], 8, 20, [false, true], 0.5));
    // 柄頭: 刃と同じ面の円盤(輪を Z に沿って積む)
    const disc = [];
    for (let i = 0; i <= 4; i++) {
      const z = -0.3 + 0.6 * i / 4, a = Math.abs(z) / 0.3, r = 0.72 * Math.sqrt(1 - 0.5 * a * a);
      const pts = [];
      for (let k = 0; k < 12; k++) { const t = k / 12 * Math.PI * 2; pts.push([Math.cos(t) * r, 0.62 + Math.sin(t) * r, z]); }
      disc.push({pts, v: 20 + i * 4});
    }
    parts.push(loft('pommel', disc, 'brass', j => [j / 12 * 16, (j + 1) / 12 * 16], [true, true]));
    group('dagger', parts);
    return done(parts);
  };

  // 槍: 全長 20.9。梣の柄、革の握り巻き、鉄の石突き、麻で縛った袋穂、木の葉形の穂先(鎬あり)
  MW.spear = function () {
    clear();
    const parts = [];
    const shaft = [];
    for (let i = 0; i <= 10; i++) {
      const s = i / 10, y = 0.9 + (15.5 - 0.9) * s;
      shaft.push([y, 0.33 - 0.04 * s]);
    }
    parts.push(lathe('shaft', 'ash', shaft, 8, 8, [false, false], 0.5));
    parts.push(lathe('butt', 'darksteel', [[0.0, 0.08], [0.15, 0.26], [0.6, 0.36], [1.05, 0.38], [1.15, 0.34]], 8, 30, [true, true], 0.5));
    parts.push(lathe('wrap', 'leather', [[4.6, 0.33], [4.7, 0.38], [8.9, 0.38], [9.0, 0.33]], 8, 14, [false, false], 0.5));
    parts.push(lathe('binding', 'linen', [[14.6, 0.3], [14.7, 0.35], [15.5, 0.36], [15.6, 0.3]], 8, 30, [false, false], 0.5));
    parts.push(lathe('socket', 'darksteel', [[15.5, 0.37], [15.65, 0.42], [16.6, 0.33], [17.25, 0.24], [17.45, 0.18]], 8, 30, [true, true], 0.5));
    parts.push(lathe('socket_ring', 'brass', [[15.55, 0.41], [15.62, 0.46], [15.8, 0.46], [15.86, 0.41]], 8, 30, [false, false], 0.5));
    // 穂先: 細長い菱形。肩(s=0.2)まで張り、そこから先へ少し窪んだ直線で鋭く尖る。鎬を立てる
    parts.push(blade('head', 16.95, 3.95,
      s => s < 0.2 ? 0.34 + 1.06 * Math.pow(s / 0.2, 0.6) : 1.4 * Math.pow(1 - (s - 0.2) / 0.8, 1.25) + 0.01,
      s => 0.2 * (1 - 0.75 * s) + 0.02, s => -0.08 * (1 - s), 16));
    group('spear', parts);
    return done(parts);
  };

  // 杖: 全長 20.3。胡桃の柄、真鍮の石突きと帯、革の握り、上は三本の木の爪が煙水晶を抱く
  // o.grip: 握りの革の [下, 上](既定は下の端の近く。Iron's Spells の杖と同じ置き方なら手は真ん中寄り)
  MW.staff = function (o) {
    const gr = (o && o.grip) || [1.8, 6.0];
    clear();
    const parts = [];
    const shaft = [];
    for (let i = 0; i <= 12; i++) {
      const s = i / 12, y = 0.8 + (16.2 - 0.8) * s;
      shaft.push([y, (0.32 + 0.08 * s) * (1 + 0.05 * Math.sin(s * 23)), (0.32 + 0.08 * s) * (1 + 0.05 * Math.cos(s * 19))]);
    }
    parts.push(lathe('shaft', 'walnut', shaft, 8, 7, [false, false], 0.5));
    parts.push(lathe('foot', 'brass', [[0.0, 0.1], [0.12, 0.24], [0.7, 0.36], [0.95, 0.38], [1.05, 0.34]], 8, 30, [true, true], 0.5));
    const gw = y => 0.34 + 0.06 * (y - 0.8) / 15.4;
    parts.push(lathe('grip', 'leather', [[gr[0], gw(gr[0])], [gr[0] + 0.1, gw(gr[0]) + 0.07], [gr[1] - 0.1, gw(gr[1]) + 0.07], [gr[1], gw(gr[1])]], 10, 14, [false, false], 0.5));
    [gr[0] - 0.15, gr[1] + 0.15].forEach((y, i) => parts.push(lathe('grip_band' + i, 'brass', [[y - 0.12, gw(y) + 0.02], [y - 0.08, gw(y) + 0.09], [y + 0.08, gw(y) + 0.09], [y + 0.12, gw(y) + 0.02]], 8, 20, [false, false], 0.5)));
    parts.push(lathe('band', 'brass', [[15.6, 0.42], [15.7, 0.5], [16.15, 0.5], [16.25, 0.44]], 8, 30, [false, false], 0.5));
    // 爪: 帯の上から外へ開いて石の上で内へ閉じる
    for (let k = 0; k < 3; k++) {
      const ang = k / 3 * Math.PI * 2 + Math.PI / 6;
      const rings = [];
      for (let i = 0; i <= 9; i++) {
        const s = i / 9, y = 16.0 + 4.2 * s;
        const r = 0.15 + 1.0 * Math.sin(Math.PI * Math.min(1, s * 1.05)) * (1 - 0.25 * s);
        const th = 0.2 * (1 - 0.7 * s) + 0.04;
        rings.push({pts: ringY(y, th, th, 6, 0, Math.cos(ang) * r, Math.sin(ang) * r), v: 4 + y * 6});
      }
      parts.push(loft('claw' + k, rings, 'walnut', j => [j / 6 * 16, (j + 1) / 6 * 16], [false, true]));
    }
    // 煙水晶: 六角の両錐
    parts.push(lathe('crystal', 'crystal', [[16.6, 0.02], [17.3, 0.55], [17.9, 0.68], [19.0, 0.62], [19.8, 0.02]], 6, 40, [false, false], 0));
    group('staff', parts);
    return done(parts);
  };
  return ['dagger', 'spear', 'staff'];
})();

// ------------------------------------------------------------------ 弓(段ごと)。形の数値は tools/gen_bow.py の計算(弦の長さが一定)を
// tools/blockbench/bow_stages.json で受け取る。弓の平面 (u 弓の縦, f 的の側, s 横) をブロック単位で受け、Blockbench では (X, Y, Z) = 16 × (f, u, -s)
(function () {
  const {loft, group, clear} = MW;
  const B = (u, f, s) => [f * 16, u * 16, -s * 16];
  // 平面の点 p=(u,f)・接線 t の所の断面(角を落とした四角 8 点)。h: 背腹の厚み、w: 横幅。並び 0 = 背(的の側)から
  function sect(p, t, w, h, s0) {
    let n = [-t[1], t[0]];
    if (n[1] < 0) n = [-n[0], -n[1]];
    const c = 0.72, out = [];
    [[1, c], [c, 1], [-c, 1], [-1, c], [-1, -c], [-c, -1], [c, -1], [1, -c]].forEach(([a, b]) => {
      out.push(B(p[0] + n[0] * a * h / 2, p[1] + n[1] * a * h / 2, (s0 || 0) + b * w / 2));
    });
    return out;
  }
  const around = n => j => [j / n * 16, (j + 1) / n * 16];
  const tube = (name, mat, pts, tans, w, h, vs, caps) =>
    loft(name, pts.map((p, i) => ({pts: sect(p, tans[i], w(i / (pts.length - 1)), h(i / (pts.length - 1))), v: vs(i)})), mat, around(8), caps);
  const norm = d => { const l = Math.hypot(d[0], d[1]); return [d[0] / l, d[1] / l]; };
  // 矢の向き(f)に沿った輪: 中心 (u, s)、半径 r、n 角
  function ringF(f, r, n, u, s, ph) {
    const out = [];
    for (let k = 0; k < n; k++) { const a = (k + (ph || 0)) / n * Math.PI * 2; out.push(B(u + Math.cos(a) * r, f, s + Math.sin(a) * r)); }
    return out;
  }
  const latheF = (name, mat, prof, n, u, s, caps, ph) =>
    loft(name, prof.map(q => ({pts: ringF(q[0], q[1], n, u, s, ph), v: 8 + q[0] * 90})), mat, around(n), caps);

  // 弓の作りの系統(D.style。gen_bb_weapons.BB_BOW_FAMILIES)。lw/lh: 腕の幅・厚み (根元, 先までの減り)、LM: 腕の断面 8 面の素材(0 = 背)
  const LM0 = ['lacquer', 'lacquer', 'walnut', 'horn', 'horn', 'horn', 'walnut', 'lacquer'];
  MW.BOW_STYLES = {
    base: {lw: [0.100, 0.035], lh: [0.075, 0.027], LM: LM0, bands: true, riser: 'walnut', grip: 'leather', ear: 'bone', ew: [0.060, 0.013], eh: [0.050, 0.008], cap: 'darksteel'},
    // 平弓: 幅広で薄い一本木、先へ細る
    flat: {lw: [0.175, 0.115], lh: [0.040, 0.016], LM: ['walnut', 'walnut', 'ash', 'ash', 'ash', 'ash', 'ash', 'walnut'], bands: false, riser: 'walnut', grip: 'linen', ear: 'walnut', ew: [0.050, 0.02], eh: [0.034, 0.01], cap: 'horn'},
    // 騎馬弓: 短い腕と太い反りの耳(漆)、骨の先
    reflex: {lw: [0.090, 0.030], lh: [0.082, 0.030], LM: LM0, bands: true, riser: 'lacquer', grip: 'leather', ear: 'lacquer', ew: [0.078, 0.022], eh: [0.066, 0.016], cap: 'bone'},
    // 戦弓: 背に鋼の板を重ね、耳の先に刃
    war: {lw: [0.112, 0.040], lh: [0.080, 0.030], LM: ['darksteel', 'darksteel', 'walnut', 'walnut', 'walnut', 'walnut', 'walnut', 'darksteel'], bands: true, riser: 'darksteel', grip: 'leather', ear: 'darksteel', ew: [0.060, 0.013], eh: [0.050, 0.008], cap: 'darksteel', plates: [1, 3, 5, 7, 9], blade: true},
    // 骨弓: 骨の腕を革紐で縛る
    bone: {lw: [0.096, 0.030], lh: [0.080, 0.030], LM: ['bone', 'bone', 'bone', 'bone', 'bone', 'bone', 'bone', 'bone'], bands: false, riser: 'horn', grip: 'linen', ear: 'bone', ew: [0.064, 0.016], eh: [0.054, 0.010], cap: 'horn', binds: [0.22, 0.46, 0.70]},
    // レイドの固有の弓(weapons_unique.js と同じボスの意匠)。spines: 背の棘、tips: 耳の先の飾り [角度(背の側へ), 長さ, 横幅, 厚み, 素材]、curl: 耳の先の巻き角
    raid_crater_dragon: {lw: [0.112, 0.040], lh: [0.082, 0.030], LM: ['darksteel', 'darksteel', 'walnut', 'walnut', 'walnut', 'walnut', 'walnut', 'darksteel'], riser: 'darksteel', ear: 'bone', cap: 'bone',
      spines: {at: [1, 3, 5, 7, 9], mat: 'bone', len: 0.10}, tips: [[35, 0.16, 0.03, 0.05, 'bone']]},
    raid_star_ram: {lw: [0.092, 0.030], lh: [0.080, 0.030], LM: LM0, riser: 'lacquer', ear: 'horn', ew: [0.074, 0.02], eh: [0.062, 0.014], cap: 'horn', curl: {r: 0.09, turns: 1.1, mat: 'horn'}},
    raid_mask_owl: {LM: ['walnut', 'walnut', 'walnut', 'ash', 'ash', 'ash', 'walnut', 'walnut'], bands: true, riser: 'walnut', ear: 'darksteel', cap: 'darksteel',
      tips: [[20, 0.17, 0.006, 0.05, 'feather'], [45, 0.15, 0.006, 0.05, 'linen'], [70, 0.12, 0.006, 0.045, 'feather']]},
    raid_vessel_colossus: {LM: LM0, riser: 'bone', grip: 'linen', ear: 'bone', cap: 'brass', plates: [1, 4, 7, 10], plateMat: 'brass', binds: [0.35, 0.62], bindMat: 'bone'},
    raid_frost_wyvern: {LM: ['steel', 'steel', 'walnut', 'steel', 'steel', 'steel', 'walnut', 'steel'], riser: 'darksteel', ear: 'steel', cap: 'darksteel',
      spines: {at: [2, 5, 8], mat: 'steel', len: 0.08}, tips: [[15, 0.14, 0.03, 0.04, 'steel'], [55, 0.10, 0.03, 0.035, 'steel']]},
    raid_grudge_whale: {lw: [0.100, 0.030], lh: [0.082, 0.030], LM: ['bone', 'bone', 'bone', 'bone', 'bone', 'bone', 'bone', 'bone'], bands: false, riser: 'leather', grip: 'linen', ear: 'bone', cap: 'darksteel',
      binds: [0.3, 0.6], tips: [[60, 0.13, 0.008, 0.07, 'leather'], [-60, 0.13, 0.008, 0.07, 'leather']]},
  };
  // 平面の点 p を、接線 t に直交する背の向き(f の正)へ d ずらす
  const toBack = (p, t, d) => { let n = [-t[1], t[0]]; if (n[1] < 0) n = [-n[0], -n[1]]; return [p[0] + n[0] * d, p[1] + n[1] * d]; };

  MW.bow = function (stage, D) {
    clear();
    const st = D.stages[stage], G = D.grip, parts = [];
    const S = Object.assign({}, MW.BOW_STYLES.base, MW.BOW_STYLES[D.style] || {});
    const LW = a => S.lw[0] - S.lw[1] * a, LH = a => S.lh[0] - S.lh[1] * a;
    // 握りの台(胡桃)と革巻き、矢の棚(真鍮)
    const riser = [];
    for (let i = 0; i <= 10; i++) {
      const u = -G - 0.05 + (2 * G + 0.1) * i / 10, bulge = 0.012 * Math.cos(Math.PI * u / (2 * G + 0.1));
      const top = 0.075 + bulge, bot = -0.052;
      riser.push({pts: sect([u, (top + bot) / 2], [1, 0], 0.108, top - bot), v: 10 + u * 160});
    }
    parts.push(loft('riser', riser, S.riser, around(8), [true, true]));
    const wrap = [];
    for (let i = 0; i <= 4; i++) {
      const u = -0.08 + 0.16 * i / 4, top = 0.075 + 0.012 * Math.cos(Math.PI * u / (2 * G + 0.1)) + 0.008, bot = -0.06;
      wrap.push({pts: sect([u, (top + bot) / 2], [1, 0], 0.124, top - bot), v: 10 + u * 300});
    }
    parts.push(loft('grip', wrap, S.grip, around(8), [false, false]));
    parts.push(loft('rest', [G - 0.035, G - 0.005].map(u => ({pts: sect([u, 0], [1, 0], 0.03, 0.06, 0.06), v: 40})), 'brass', around(8), [true, true]));
    // 腕・耳・弦受け・弦(上下)
    [1, -1].forEach(side => {
      const P = p => side > 0 ? p : [-p[0], p[1]];
      const T = t => side > 0 ? t : [-t[0], t[1]];
      const tag = side > 0 ? '_up' : '_low';
      const lp = st.limb.map(P), lt = st.tan.map(T);
      // 背 = 漆、腹 = 角、横 = 胡桃
      const LM = S.LM, nl = lp.length - 1;
      parts.push(loft('limb' + tag, lp.map((p, i) => {
        const a = i / nl;
        return {pts: sect(p, lt[i], LW(a), LH(a)), v: 4 + a * 120};
      }), j => LM[j], around(8), [false, false]));
      // 背の鋼の板(戦弓)
      (S.plates || []).filter(i => i + 1 <= nl).forEach((i, k) => {
        parts.push(loft('plate' + k + tag, [i + 0.08, i + 0.92].map(f => {
          const j = Math.floor(f), w = f - j, p = [lp[j][0] + (lp[j + 1][0] - lp[j][0]) * w, lp[j][1] + (lp[j + 1][1] - lp[j][1]) * w], a = f / nl;
          return {pts: sect(toBack(p, lt[j], LH(a) / 2 + 0.006), lt[j], LW(a) * 0.9, 0.014), v: 50 + k * 12 + w * 10};
        }), S.plateMat || 'steel', around(8), [true, true]));
      });
      // 背の棘(竜・飛竜): 背から根元の向きへ少し寝かせて
      if (S.spines) S.spines.at.filter(i => i <= nl).forEach((i, k) => {
        const p = lp[i], t = lt[i], a = i / nl, b0 = toBack(p, t, LH(a) / 2 - 0.004), d = norm([b0[0] - p[0] + t[0] * 0.012, b0[1] - p[1] + t[1] * 0.012]);
        const len = S.spines.len * (1 - 0.4 * a);
        parts.push(tube('spine' + k + tag, S.spines.mat, [b0, [b0[0] + d[0] * len * 0.5, b0[1] + d[1] * len * 0.5], [b0[0] + d[0] * len, b0[1] + d[1] * len]], [d, d, d], q => 0.004 + 0.03 * (1 - q), q => 0.004 + 0.035 * (1 - q), q => 80 + q * 10, [true, true]));
      });
      // 革紐の縛り(骨弓)
      (S.binds || []).forEach((a, k) => {
        const i = Math.round(a * nl), p = lp[i], t = lt[i];
        parts.push(loft('bind' + k + tag, [-0.022, 0.022].map(d => ({pts: sect([p[0] + t[0] * d, p[1] + t[1] * d], t, LW(i / nl) + 0.016, LH(i / nl) + 0.016), v: 70 + k * 8})), S.bindMat || 'leather', around(8), [true, true]));
      });
      // 根元と先の真鍮の輪
      (S.bands ? [[0, 1], [lp.length - 2, lp.length - 1]] : []).forEach(([i0, i1], r) => {
        const a0 = i0 / (lp.length - 1), a1 = i1 / (lp.length - 1);
        const q0 = lp[i0], q1 = [lp[i0][0] + (lp[i1][0] - lp[i0][0]) * 0.45, lp[i0][1] + (lp[i1][1] - lp[i0][1]) * 0.45];
        parts.push(loft('band' + r + tag, [[q0, a0], [q1, (a0 + a1) / 2]].map(([q, a]) => ({pts: sect(q, lt[i0], LW(a) + 0.012, LH(a) + 0.012), v: 30 + a * 40})), 'brass', around(8), [false, false]));
      });
      // 耳(骨)、先は弦を掛ける黒い筈
      const ed = T(st.ear_dir), ep = st.ear.map(P);
      const ets = ep.map(() => ed);
      parts.push(tube('ear' + tag, S.ear, ep.slice(0, -1), ets, a => S.ew[0] - S.ew[1] * a, a => S.eh[0] - S.eh[1] * a, i => 6 + i * 20, [true, false]));
      parts.push(tube('nockcap' + tag, S.cap, ep.slice(-2), ets, a => 0.047 - 0.01 * a, a => 0.043 - 0.012 * a, i => 60 + i * 10, [false, true]));
      // 弦受け: 耳の付け根の腹の側
      let nb = [-ed[1], ed[0]];
      if (nb[1] > 0) nb = [-nb[0], -nb[1]];
      const b0 = ep[0];
      parts.push(loft('bridge' + tag, [-0.014, 0.014].map(x => ({pts: sect([b0[0] + nb[0] * 0.024 + ed[0] * x, b0[1] + nb[1] * 0.024 + ed[1] * x], ed, 0.034, 0.014), v: 90})), 'bone', around(8), [true, true]));
      // 耳の背に沿う刃(戦弓): 耳の付け根から筈の先の外まで、背の側へ寄せる。刃の面は弓の平面に沿う(横に薄く、背腹に広い)
      if (S.blade) {
        const e0 = ep[0], e1 = ep[ep.length - 1], o = 0.036;
        const q0 = [e0[0] - nb[0] * o, e0[1] - nb[1] * o], q1 = [e1[0] - nb[0] * o + ed[0] * 0.13, e1[1] - nb[1] * o + ed[1] * 0.13];
        const qs = [0, 0.35, 0.7, 1].map(f => [q0[0] + (q1[0] - q0[0]) * f, q0[1] + (q1[1] - q0[1]) * f]);
        parts.push(tube('blade' + tag, 'steel', qs, qs.map(() => ed), () => 0.014, a => 0.004 + 0.07 * Math.sin(Math.PI * Math.min(1, 0.25 + a * 0.9)), i => 20 + i * 12, [true, true]));
      }
      // 耳の先の飾り(羽根・棘・尾びれ): 耳の先から、耳の向きを背の側へ deg 度まわした向きへ
      const e1 = ep[ep.length - 1], bk = [-nb[0], -nb[1]];
      (S.tips || []).forEach(([deg, len, w, h, mat], k) => {
        const r = deg * Math.PI / 180, d = norm([ed[0] * Math.cos(r) + bk[0] * Math.sin(r), ed[1] * Math.cos(r) + bk[1] * Math.sin(r)]);
        const q0 = [e1[0] - ed[0] * 0.03, e1[1] - ed[1] * 0.03];
        parts.push(tube('tip' + k + tag, mat, [q0, [q0[0] + d[0] * len * 0.5, q0[1] + d[1] * len * 0.5], [q0[0] + d[0] * len, q0[1] + d[1] * len]], [d, d, d],
          a => w * (1 - 0.7 * a) + 0.004, a => h * Math.sin(Math.PI * Math.min(1, 0.15 + a)) + 0.004, i => 90 + i * 10, [true, true]));
      });
      // 巻き角(羊): 耳の先から背の側へ巻く
      if (S.curl) {
        const C = S.curl, c = [e1[0] + bk[0] * C.r, e1[1] + bk[1] * C.r], pts = [], tans = [];
        const a0 = Math.atan2(e1[1] - c[1], e1[0] - c[0]), dir = (ed[0] * bk[1] - ed[1] * bk[0]) > 0 ? 1 : -1;
        for (let i = 0; i <= 14; i++) {
          const t = i / 14, a = a0 + dir * t * C.turns * Math.PI * 2, rr = C.r * (1 - 0.55 * t);
          pts.push([c[0] + Math.cos(a) * rr, c[1] + Math.sin(a) * rr]);
          tans.push([-Math.sin(a) * dir, Math.cos(a) * dir]);
        }
        parts.push(tube('curl' + tag, C.mat, pts, tans, a => 0.05 * (1 - 0.6 * a) + 0.01, a => 0.045 * (1 - 0.6 * a) + 0.01, i => 30 + i * 6, [false, true]));
      }
      // 弦(麻)と、ノックの周りの巻き
      const sp = st.string.map(P);
      for (let i = 0; i < sp.length - 1; i++) {
        const t = norm([sp[i + 1][0] - sp[i][0], sp[i + 1][1] - sp[i][1]]);
        parts.push(tube('string' + i + tag, 'linen', [sp[i], sp[i + 1]], [t, t], () => 0.011, () => 0.011, k => 4 + k * 100, [false, false]));
      }
      const t0 = norm([sp[1][0] - sp[0][0], sp[1][1] - sp[0][1]]);
      parts.push(tube('serving' + tag, 'darksteel', [sp[0], [sp[0][0] + t0[0] * 0.07, sp[0][1] + t0[1] * 0.07]], [t0, t0], () => 0.017, () => 0.017, k => 20 + k * 10, [false, true]));
    });
    // 矢: 柄(梣)・矢じり(鋼の木の葉)・矢羽 3 枚・矢筈
    if (st.arrow) {
      const tail = -st.nock, head = -st.nock + D.draw + D.arrow_over, S = D.arrow_side;
      parts.push(latheF('arrow_nock', 'darksteel', [[tail, 0.013], [tail + 0.03, 0.013]], 6, 0, S, [true, false]));
      parts.push(latheF('arrow_shaft', 'ash', [[tail + 0.03, 0.0095], [head - 0.075, 0.0095]], 6, 0, S, [false, false]));
      parts.push(latheF('arrow_socket', 'darksteel', [[head - 0.08, 0.011], [head - 0.06, 0.012]], 6, 0, S, [false, false]));
      parts.push(latheF('arrow_head', 'steel', [[head - 0.062, 0.012], [head - 0.045, 0.024], [head - 0.02, 0.018], [head, 0.001]], 4, 0, S, [false, false], 0));
      [0, 120, 240].forEach((ang, i) => {
        const r = ang * Math.PI / 180, du = Math.cos(r), ds = Math.sin(r), f0 = tail + 0.05, f1 = tail + 0.175;
        const prof = [[f0, 0.004], [f0 + 0.025, 0.040], [f1 - 0.02, 0.026], [f1, 0.006]];
        const rings = prof.map(([f, h]) => {
          const pts = [];
          [[0.008, 0.0016], [h, 0.0016], [h, -0.0016], [0.008, -0.0016]].forEach(([a, b]) => pts.push(B(du * a - ds * b, f, S + ds * a + du * b)));
          return {pts, v: 8 + (f - tail) * 400};
        });
        parts.push(loft('fletch' + i, rings, 'feather', around(4), [true, true]));
      });
    }
    group('bow', parts);
    Canvas.updateAll();
    return parts.length;
  };
  return 'bow';
})();

// ------------------------------------------------------------------ 書き出し(別の作業が同じ Blockbench を使うので、1 回の実行の中で
// 自分のプロジェクトを作る → 組む → OBJ と .bbmodel を書く → 閉じる → 元のプロジェクトへ戻す。途中で他の作業が割り込まない)
// o: {tex: 素材の絵の名前, mats: 素材の名前の並び, w: 絵の幅, file: 書き出す名前, args: 組む関数へ渡す物}
MW.make = function (name, dir, o) {
  o = o || {};
  const prev = Project;
  newProject(Formats.free);
  Project.name = 'mmmo_' + (o.file || name);
  const w = o.w || 128;
  Project.texture_width = w; Project.texture_height = 128;
  MW.MAT = {};
  (o.mats || ['steel', 'darksteel', 'brass', 'leather', 'walnut', 'ash', 'linen', 'crystal']).forEach((m, i) => MW.MAT[m] = i);
  const t = new Texture({name: o.tex || 'weapons'}).fromPath(dir + (o.tex || 'weapons') + '.png');
  t.add(false); t.uv_width = w; t.uv_height = 128;
  const n = MW[name].apply(null, o.args || []);
  const file = o.file || name;
  Blockbench.writeFile(dir + file + '.obj', {content: Codecs.obj.compile(), savetype: 'text'});
  Blockbench.writeFile(dir + file + '.bbmodel', {content: Codecs.project.compile(), savetype: 'text'});
  const faces = Mesh.all.reduce((a, m) => a + Object.keys(m.faces).length, 0);
  const mine = Project;
  mine.saved = true;
  mine.close(true);
  if (prev) prev.select();
  return {file, parts: n, faces, back: prev ? prev.name : null};
};
