// 落とし物の見た目ごとの剣・槍・短剣(tools/gen_bb_weapons.py の説明を参照。weapons.js の MW の後に流す)。
// 形の決まりは tools/gen_gear3d.py の weapon_params(w の鍵)と同じ: 刃の形 sword / spear / dagger、鍔 sguard / dguard、柄頭 spommel / dpommel、
// 握り sgrip / dgrip、刃の芯 score、長さ slen / dlen、幅 swid、鍔の幅 sgw、柄の長さ shaft、帯 bands、石突き butt、房 tassel。
// 寸法は gen_gear3d の箱と同じ数(1 = 手持ちの絵の 1 画素)。横と厚みは K 倍に細める(写実寄り)。
// 素材の列: steel 刃、darksteel 二の金属、brass 飾りの金属、leather 革、walnut 握りの木、ash 柄の木、linen 布、crystal 宝石、bone 骨、accent / accent2 主題の色
(function () {
  const {loft, group, clear} = MW;
  const K = 0.62;
  const sub = (a, b) => [a[0] - b[0], a[1] - b[1], a[2] - b[2]];
  const add = (a, b, k) => [a[0] + b[0] * k, a[1] + b[1] * k, a[2] + b[2] * k];
  const nrm = a => { const l = Math.hypot(a[0], a[1], a[2]) || 1; return [a[0] / l, a[1] / l, a[2] / l]; };
  const crs = (a, b) => [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]];
  const around = n => j => [j / n * 16, (j + 1) / n * 16];
  const BLADE_U = [[0.5, 2.5], [6, 12], [13, 15.5], [15.5, 13], [12, 6], [2.5, 0.5], [0.5, 2.5], [6, 12], [13, 15.5], [15.5, 13], [12, 6], [2.5, 0.5]];
  const CORE = [2, 3, 8, 9];

  // 道に沿って断面を積む。sect(i, s) → [[a, b]..](a = 道に直角で XY の面の中、b = 厚みの向き)
  function sweep(name, mat, pts, sect, segU, caps) {
    const rings = [];
    let acc = 0;
    for (let i = 0; i < pts.length; i++) {
      const t = nrm(sub(pts[Math.min(i + 1, pts.length - 1)], pts[Math.max(i - 1, 0)]));
      let a = [t[1], -t[0], 0];
      if (Math.hypot(a[0], a[1]) < 1e-6) a = [1, 0, 0];
      a = nrm(a);
      const b = nrm(crs(a, t));
      if (i) acc += Math.hypot(...sub(pts[i], pts[i - 1]));
      const s = i / (pts.length - 1);
      rings.push({pts: sect(i, s).map(([p, q]) => add(add(pts[i], a, p), b, q)), v: 2 + acc * 2});
    }
    return loft(name, rings, mat, segU, caps);
  }
  // 丸い筒(楕円も可)。r(s) は数か [rx, rz]
  function tube(name, mat, pts, r, n, caps, phase) {
    n = n || 6;
    return sweep(name, mat, pts, (i, s) => {
      const rr = typeof r === 'function' ? r(s) : r;
      const rx = Array.isArray(rr) ? rr[0] : rr, rz = Array.isArray(rr) ? rr[1] : rr;
      const out = [];
      for (let k = 0; k < n; k++) { const a = (k + (phase === undefined ? 0.5 : phase)) / n * Math.PI * 2; out.push([Math.cos(a) * rx, Math.sin(a) * rz]); }
      return out;
    }, around(n), caps || [true, true]);
  }
  // 軸 Y の回転体。prof: [[y, r, rz?]..]
  function turn(name, mat, prof, n, caps, phase, cx, cz) {
    const rings = prof.map(p => {
      const pts = [];
      for (let k = 0; k < n; k++) {
        const a = (k + (phase === undefined ? 0.5 : phase)) / n * Math.PI * 2;
        pts.push([(cx || 0) + Math.cos(a) * p[1], p[0], (cz || 0) + Math.sin(a) * (p[2] === undefined ? p[1] : p[2])]);
      }
      return {pts, v: 4 + p[0] * 6};
    });
    return loft(name, rings, mat, around(n), caps || [true, true]);
  }
  // 尖り(角錐): p0 から dir へ len、根元の太さ r
  function spike(name, mat, p0, dir, len, r, n, rz) {
    const d = nrm(dir);
    return tube(name, mat, [p0, add(p0, d, len * 0.5), add(p0, d, len)], s => {
      const k = Math.max(0.03, 1 - s) ;
      return [r * k, (rz || r) * k];
    }, n || 4, [true, false], 0);
  }
  // 刃の断面(weapons.js の bladeRing を道の向きへ)
  function bladeSect(w, t, fd, back) {
    return MW.bladeRing(0, Math.max(w, 0.02), Math.max(t, 0.01), fd, back).map(p => [p[0], p[2]]);
  }
  // 刃の道に沿った刃。w(s)・t(s)・fd(s)、mat: 素材の名前、core: 芯の素材(平地の真ん中)
  function edgeAlong(name, pts, w, t, fd, mat, core, back) {
    return sweep(name, j => (core && CORE.includes(j)) ? core : mat, pts, (i, s) => bladeSect(w(s), t(s), fd(s), back),
      j => (core && CORE.includes(j)) ? [5, 11] : BLADE_U[j], [true, false]);
  }

  // gen_gear3d の刃の区切り [(幅, 長さ, 横のずれ)] → 道と幅(先は 0 へ尖る)
  function segPath(segs, y0, x0) {
    const ctrl = [[y0, segs[0][0], segs[0][2] || 0]];
    let y = y0;
    segs.forEach(s => { ctrl.push([y + s[1] / 2, s[0], s[2] || 0]); y += s[1]; });
    const last = segs[segs.length - 1];
    // 幅の広い先(鉈・幅広の短剣)は、丸く見えないように先を少し伸ばして尖らせる
    if (last[0] > 1.5) y += last[0] * 0.45;
    ctrl.push([y, 0, last[2] || 0]);
    const yEnd = y, n = Math.max(6, Math.ceil((yEnd - y0) / 0.55));
    const at = (yy, k) => {
      for (let i = 0; i < ctrl.length - 1; i++) {
        if (yy <= ctrl[i + 1][0] || i === ctrl.length - 2) {
          const u = Math.min(1, Math.max(0, (yy - ctrl[i][0]) / ((ctrl[i + 1][0] - ctrl[i][0]) || 1)));
          return ctrl[i][k] + (ctrl[i + 1][k] - ctrl[i][k]) * u;
        }
      }
      return ctrl[ctrl.length - 1][k];
    };
    const ys = [], ws = [], dx = [];
    for (let i = 0; i <= n; i++) { const yy = y0 + (yEnd - y0) * i / n; ys.push(yy); ws.push(at(yy, 1)); dx.push(at(yy, 2)); }
    // 横のずれをならす(箱の段差を曲線へ)
    const sm = dx.map((_, i) => { let s = 0, c = 0; for (let k = -2; k <= 2; k++) { const j = i + k; if (j >= 0 && j <= n) { s += dx[j]; c++; } } return s / c; });
    sm[0] = dx[0];
    return {pts: ys.map((yy, i) => [(x0 || 0) + sm[i], yy, 0]), ws, yEnd, xEnd: (x0 || 0) + sm[n], dxAt: yy => (x0 || 0) + at(yy, 2), wAt: yy => at(yy, 1)};
  }
  // 区切りから刃を作る。o: {mat, core, thick, fuller, back, x0}
  function segBlade(name, segs, y0, o) {
    o = o || {};
    const P = segPath(segs, y0, o.x0);
    const n = P.ws.length - 1;
    const W = s => P.ws[Math.min(n, Math.round(s * n))] * K;
    const th = o.thick || 0.2;
    const fd = o.fuller ? (s => (s > 0.05 && s < 0.62) ? 0.07 * Math.min(1, (s - 0.05) / 0.06, (0.62 - s) / 0.1) : 0) : (() => 0);
    const part = edgeAlong(name, P.pts, W, s => th * (1 - 0.55 * s) + 0.015, fd, o.mat || 'steel', o.core, o.back);
    return {part, P, yEnd: P.yEnd};
  }

  // ------------------------------------------------------------------ 握り・柄頭・鍔(gen_gear3d の grip2 / pommel2 / guard2 と同じ型)
  function grip(parts, style, y0, len, r) {
    const N = Math.max(4, Math.round(len / 0.5));
    const prof = [];
    for (let i = 0; i <= N; i++) {
      const s = i / N, y = y0 + len * s;
      let rr = r * (1 + 0.08 * Math.sin(Math.PI * s));
      if (style === 'cloth' || style === 'wire' || style === 'wrap') rr *= (i % 2 ? 1.07 : 0.97);
      prof.push([y, rr, rr * 0.88]);
    }
    const mat = {cloth: 'linen', wood: 'walnut', bone: 'bone', wire: 'darksteel'}[style] || 'leather';
    if (style === 'bone') {
      const segs = Math.max(2, Math.round(len / 1.4));
      for (let k = 0; k < segs; k++) {
        const a = y0 + len * k / segs, b = y0 + len * (k + 1) / segs, rr = r * (k % 2 ? 1.12 : 1.0);
        parts.push(turn('grip' + k, 'bone', [[a, rr * 0.85], [a + 0.12, rr], [b - 0.12, rr], [b, rr * 0.85]], 8, [true, true]));
      }
    } else {
      parts.push(turn('grip', mat, prof, 8, [false, false]));
    }
    if (style === 'wood') [0.3, 0.7].forEach((f, k) => { const y = y0 + len * f; parts.push(turn('gband' + k, 'brass', [[y - 0.15, r * 1.08], [y - 0.1, r * 1.2], [y + 0.1, r * 1.2], [y + 0.15, r * 1.08]], 8, [false, false])); });
    // 口金
    const yt = y0 + len;
    parts.push(turn('ferrule', 'brass', [[yt - 0.45, r * 1.05], [yt - 0.4, r * 1.22], [yt - 0.05, r * 1.22], [yt, r * 1.1]], 8, [false, true]));
    return yt;
  }

  function pommel(parts, style, y) {
    const k = K;
    if (style === 'orb') {
      const R = 1.4 * k, c = y + R + 0.3 * k, prof = [];
      for (let i = 0; i <= 8; i++) { const a = -Math.PI / 2 + Math.PI * i / 8; prof.push([c + Math.sin(a) * R, Math.max(0.05, Math.cos(a) * R)]); }
      parts.push(turn('pommel', 'brass', prof, 8, [true, true]));
      parts.push(turn('pommel_gem', 'crystal', [[c - 0.35 * k, R * 1.02], [c - 0.2 * k, R * 1.08], [c + 0.2 * k, R * 1.08], [c + 0.35 * k, R * 1.02]], 8, [false, false]));
      parts.push(turn('pommel_neck', 'brass', [[c + R - 0.1, 0.5 * k], [y + 2.6 * k, 0.75 * k]], 8, [false, true]));
      return y + 2.6 * k;
    }
    if (style === 'pyramid') {
      parts.push(turn('pommel', 'brass', [[y, 0.05], [y + 0.05, 0.5 * k * 1.41], [y + 0.8 * k, 0.5 * k * 1.41], [y + 0.85 * k, 1.0 * k * 1.41], [y + 1.6 * k, 1.0 * k * 1.41],
        [y + 1.65 * k, 1.5 * k * 1.41], [y + 2.4 * k, 1.5 * k * 1.41], [y + 2.45 * k, 0.7 * k]], 4, [true, true], 0));
      return y + 2.45 * k;
    }
    if (style === 'tassel') {
      parts.push(turn('pommel', 'brass', [[y + 1 * k, 0.6 * k], [y + 1.2 * k, 1.0 * k], [y + 2.3 * k, 1.0 * k], [y + 2.5 * k, 0.7 * k]], 8, [true, true]));
      parts.push(tube('cord', 'linen', [[0, y + 1.1 * k, 0], [0.15, y - 1.2, 0], [0.25, y - 2.0, 0]], 0.18, 5));
      const t0 = y - 1.9, prof = [];
      for (let i = 0; i <= 6; i++) { const s = i / 6; prof.push([t0 - 1.6 * s, (0.3 + 0.55 * Math.sin(Math.PI * Math.min(1, s * 1.4) * 0.6)) * k * 1.4 * (i % 2 ? 1.06 : 0.96)]); }
      parts.push(turn('tuft', 'linen', prof.reverse(), 8, [true, true], 0.5, 0.25));
      return y + 2.5 * k;
    }
    if (style === 'fang') {
      parts.push(turn('pommel', 'brass', [[y + 1.4 * k, 0.7 * k], [y + 1.6 * k, 1.0 * k], [y + 2.3 * k, 1.0 * k], [y + 2.5 * k, 0.7 * k]], 8, [true, true]));
      const pts = [];
      for (let i = 0; i <= 6; i++) { const s = i / 6; pts.push([0.5 * k * s * s, y + 1.5 * k - 2.4 * k * s, 0]); }
      parts.push(tube('fang', 'bone', pts, s => [0.55 * k * (1 - 0.92 * s), 0.45 * k * (1 - 0.92 * s)], 6, [true, true]));
      return y + 2.5 * k;
    }
    if (style === 'block') {
      parts.push(turn('pommel', 'brass', [[y, 0.8 * k * 1.41], [y + 0.25 * k, 1.25 * k * 1.41], [y + 2.25 * k, 1.25 * k * 1.41], [y + 2.5 * k, 0.8 * k * 1.41]], 4, [true, true], 0));
      parts.push(turn('pommel_stud', 'crystal', [[y - 0.12, 0.3 * k], [y + 0.05, 0.5 * k]], 4, [true, false], 0));
      return y + 2.5 * k;
    }
    if (style === 'disc') {
      const R = 1.75 * k, c = y + 1.25 * k, rings = [];
      for (let i = 0; i <= 4; i++) {
        const z = -0.75 * k + 1.5 * k * i / 4, a = Math.abs(z) / (0.75 * k), r = R * Math.sqrt(1 - 0.45 * a * a), pts = [];
        for (let q = 0; q < 12; q++) { const t = q / 12 * Math.PI * 2; pts.push([Math.cos(t) * r, c + Math.sin(t) * r, z]); }
        rings.push({pts, v: 20 + i * 4});
      }
      parts.push(loft('pommel', rings, 'brass', around(12), [true, true]));
      [-1, 1].forEach(s => parts.push(tube('pommel_gem' + s, 'crystal', [[0, c, s * 0.7 * k], [0, c, s * 0.9 * k]], 0.75 * k, 8, [true, true])));
      return y + 2.5 * k;
    }
    if (style === 'ring') {
      const c = y + 1.4 * k, R = 1.1 * k, pts = [];
      for (let i = 0; i <= 14; i++) { const a = Math.PI / 2 + 0.35 + (Math.PI * 2 - 0.7) * i / 14; pts.push([Math.cos(a) * R, c + Math.sin(a) * R, 0]); }
      parts.push(tube('pommel', 'brass', pts, [0.38 * k, 0.5 * k], 6, [true, true]));
      parts.push(turn('pommel_neck', 'brass', [[c + R - 0.2, 0.45 * k], [y + 2.5 * k, 0.7 * k]], 8, [true, true]));
      return y + 2.5 * k;
    }
    if (style === 'gem') {
      parts.push(turn('pommel', 'brass', [[y + 0.5 * k, 0.8 * k], [y + 0.7 * k, 1.05 * k], [y + 1.3 * k, 1.05 * k], [y + 1.5 * k, 0.8 * k]], 8, [true, true]));
      parts.push(turn('pommel_gem', 'crystal', [[y - 1.3 * k, 0.02], [y - 0.2 * k, 0.95 * k], [y + 0.6 * k, 0.7 * k]], 6, [false, true], 0));
      return y + 1.5 * k;
    }
    if (style === 'spike') {
      parts.push(turn('pommel', 'brass', [[y + 0.75 * k, 0.75 * k], [y + 0.95 * k, 1.05 * k], [y + 2.05 * k, 1.05 * k], [y + 2.25 * k, 0.75 * k]], 8, [true, true]));
      parts.push(turn('pommel_spike', 'darksteel', [[y - 0.9 * k, 0.02], [y + 0.8 * k, 0.6 * k]], 4, [false, true], 0));
      return y + 2.25 * k;
    }
    parts.push(turn('pommel', 'brass', [[y, 0.7 * k], [y + 0.2 * k, 1 * k], [y + 1.8 * k, 1 * k], [y + 2 * k, 0.7 * k]], 8, [true, true]));
    return y + 2 * k;
  }

  // 鍔: 横木。prof を x の関数で作る(h 高さ・d 厚み・dy 上下)
  function bar(parts, name, mat, y, hw, h, d, dy, knob) {
    const prof = [];
    for (let i = 0; i <= 14; i++) {
      const x = -hw + 2 * hw * i / 14, a = Math.abs(x) / hw;
      const kn = knob && a > 0.84 ? Math.sin((a - 0.84) / 0.16 * Math.PI) * 0.22 : 0;
      prof.push([x, h(a, x) + kn, d(a, x) + kn, dy(a, x)]);
    }
    parts.push(MW.crossbar(name, mat, y, prof, 8));
  }
  function collar(parts, y, h, r) {
    parts.push(turn('collar', 'brass', [[y, r * 0.85], [y + 0.1, r], [y + h - 0.1, r], [y + h, r * 0.85]], 8, [true, true]));
  }

  function guard(parts, style, y, width) {
    const k = K, hw = width * k / 2;
    if (style === 'swept') {
      bar(parts, 'guard', 'brass', y + 0.6 * k, hw, a => 1.1 * k * (1 - 0.3 * a), a => 1.4 * k * (1 - 0.35 * a), (a, x) => Math.sign(x) * a * a * 1.6 * k, true);
      collar(parts, y - 0.4 * k, 2 * k, 1.0 * k);
      return y + 1.5 * k;
    }
    if (style === 'ring') {
      bar(parts, 'guard', 'brass', y + 0.75 * k, hw, a => 1.3 * k * (1 - 0.3 * a), a => 1.7 * k * (1 - 0.35 * a), () => 0, true);
      collar(parts, y - 0.5 * k, 2.5 * k, 1.2 * k);
      const pts = [];
      for (let i = 0; i <= 10; i++) { const a = Math.PI * i / 10; pts.push([0, y - 1.3 * k + Math.cos(a) * 1.3 * k * -1 + 0, -1.2 * k - Math.sin(a) * 1.6 * k]); }
      parts.push(tube('ring', 'brass', pts, 0.3 * k, 6));
      return y + 2 * k;
    }
    if (style === 'claw') {
      collar(parts, y, 1.2 * k, 1.5 * k);
      [-1, 0, 1].forEach(s => {
        const pts = [];
        for (let i = 0; i <= 6; i++) { const t = i / 6; pts.push([s * (1.1 + 1.0 * t) * k, y + 1.0 * k + (s ? 2.2 : 1.5) * k * t, 0]); }
        parts.push(tube('claw' + (s + 1), 'brass', pts, t => [0.42 * k * (1 - 0.85 * t), 0.35 * k * (1 - 0.85 * t)], 5, [true, true]));
      });
      return y + 1.2 * k;
    }
    if (style === 'none') {
      collar(parts, y, 0.8 * k, 1.0 * k);
      return y + 0.8 * k;
    }
    if (style === 'spiked') {
      bar(parts, 'guard', 'brass', y + 0.7 * k, hw, a => 1.4 * k * (1 - 0.25 * a), a => 1.8 * k * (1 - 0.3 * a), () => 0, false);
      [-1, 1].forEach(s => parts.push(spike('spike' + s, 'darksteel', [s * hw * 0.92, y + 0.9 * k, 0], [s, 1, 0], 2.2 * k, 0.5 * k)));
      parts.push(spike('spike_low', 'darksteel', [0, y, 0], [0, -1, 0], 1.6 * k, 0.5 * k));
      return y + 1.4 * k;
    }
    if (style === 'shell') {
      bar(parts, 'guard', 'brass', y + 0.6 * k, hw * 0.6, a => 1.2 * k * (1 - 0.4 * a), a => 3.6 * k * Math.sqrt(1 - 0.75 * a * a), a => -0.3 * k * a * a, false);
      parts.push(tube('guard_gem', 'crystal', [[0, y + 0.6 * k, -1.85 * k], [0, y + 0.6 * k, -2.05 * k]], [0.65 * k, 0.45 * k], 6));
      return y + 1.2 * k;
    }
    if (style === 'cross') {
      bar(parts, 'guard', 'brass', y + 0.75 * k, hw, a => 1.5 * k * (1 - 0.25 * a), a => 2 * k * (1 - 0.35 * a), () => 0, true);
      collar(parts, y - 0.5 * k, 2.5 * k, 1.25 * k);
      return y + 2 * k;
    }
    if (style === 'down') {
      bar(parts, 'guard', 'brass', y + 0.6 * k, hw, a => 1.25 * k * (1 - 0.25 * a), a => 1.5 * k * (1 - 0.3 * a), a => a * a * 1.2 * k, true);
      collar(parts, y - 0.5 * k, 2 * k, 1.0 * k);
      return y + 1.5 * k;
    }
    if (style === 'crescent') {
      bar(parts, 'guard', 'brass', y + 1.35 * k, hw, a => 1.25 * k * (1 - 0.3 * a), a => 1.5 * k * (1 - 0.3 * a), a => -a * a * 1.6 * k, true);
      collar(parts, y, 2.5 * k, 1.05 * k);
      parts.push(tube('guard_gem', 'crystal', [[0, y + 1.25 * k, -1.0 * k], [0, y + 1.25 * k, -1.25 * k]], [0.5 * k, 0.5 * k], 4));
      parts.push(tube('guard_gem2', 'crystal', [[0, y + 1.25 * k, 1.0 * k], [0, y + 1.25 * k, 1.25 * k]], [0.5 * k, 0.5 * k], 4));
      return y + 2 * k;
    }
    if (style === 'disc') {
      parts.push(turn('guard', 'brass', [[y, 1.4 * k], [y + 0.15, 1.75 * k], [y + 1 * k - 0.15, 1.75 * k], [y + 1 * k, 1.4 * k]], 12, [true, true]));
      return y + 1 * k;
    }
    if (style === 'wing') {
      collar(parts, y - 0.25 * k, 2 * k, 1.25 * k);
      [-1, 1].forEach(s => {
        const pts = [];
        for (let i = 0; i <= 6; i++) { const t = i / 6; pts.push([s * (1.0 + 4.0 * t) * k, y + (0.8 + 1.6 * t * t) * k, 0]); }
        parts.push(tube('wing' + s, 'brass', pts, t => [0.65 * k * (1 - 0.6 * t), 0.55 * k * (1 - 0.4 * t)], 6, [true, true]));
      });
      [-1, 1].forEach(s => parts.push(tube('guard_gem' + s, 'crystal', [[0, y + 0.75 * k, s * 1.15 * k], [0, y + 0.75 * k, s * 1.4 * k]], [0.55 * k, 0.4 * k], 6)));
      return y + 1.75 * k;
    }
    if (style === 'bar') {
      bar(parts, 'guard', 'brass', y + 0.5 * k, 2 * k, a => 1 * k * (1 - 0.15 * a), a => 1.5 * k * (1 - 0.2 * a), () => 0, false);
      return y + 1 * k;
    }
    return y;
  }

  // ------------------------------------------------------------------ 主題の飾り(gen_gear3d.motif_on_weapon と同じ場所に、写実寄りの形で)
  function motif(parts, m, yg, tip, kind) {
    const k = K;
    if (m === 'crystal' || m === 'salt') {
      [[-1.6, 3.5, -22.5], [1.4, 2.5, 22.5], [-0.6, 2.0, 0]].forEach(([dx, h, ang], i) => {
        const r = ang * Math.PI / 180;
        parts.push(spike('shard' + i, 'crystal', [dx * k, yg + 0.3, -0.25], [-Math.sin(r), Math.cos(r), -0.15], h * 0.9, 0.45, 6, 0.4));
      });
    } else if (m === 'root') {
      const pts = [];
      for (let i = 0; i <= 14; i++) { const t = i / 14, a = t * Math.PI * 4; pts.push([Math.cos(a) * 0.58, yg - 5 + 5 * t, Math.sin(a) * 0.5]); }
      parts.push(tube('root', 'accent', pts, 0.16, 5));
      [[0.8, 1.5, 1], [-1.1, 3, -1]].forEach(([x, dy, s], i) => {
        const p0 = [s * 0.25, yg + dy, -0.15];
        parts.push(tube('leaf' + i, 'accent2', [p0, [p0[0] + s * 0.6, p0[1] + 0.35, -0.15], [p0[0] + s * 1.3, p0[1] + 0.5, -0.15]], t => [0.08 + 0.32 * Math.sin(Math.PI * t), 0.05], 6, [true, true]));
      });
    } else if (m === 'fungus') {
      [[-1, 0], [1, -0.5]].forEach(([s, dy], i) => {
        const x = s * 3.5 * k * (kind === 'dagger' ? 0.8 : 1), y = yg + dy;
        parts.push(turn('stem' + i, 'bone', [[y, 0.22], [y + 0.9, 0.18]], 6, [true, false], 0.5, x, -0.2));
        parts.push(turn('cap' + i, 'accent', [[y + 0.8, 0.15], [y + 0.85, 0.75], [y + 1.15, 0.8], [y + 1.45, 0.55], [y + 1.6, 0.05]], 8, [true, true], 0.5, x, -0.2));
      });
    } else if (m === 'glow') {
      parts.push(turn('glow_gem', 'crystal', [[yg + 0.35, 0.02], [yg + 0.9, 0.55], [yg + 1.45, 0.02]], 4, [false, false], 0, 0, -0.55));
    } else if (m === 'web') {
      for (let q = 0; q < 3; q++) parts.push(tube('silk' + q, 'accent', [[-1.4, yg + 0.6 + q * 1.3, -0.25], [0, yg + 0.75 + q * 1.3, -0.25], [1.4, yg + 0.6 + q * 1.3, -0.25]], 0.06, 4));
      [-1, 1].forEach(s => parts.push(tube('silkv' + s, 'accent', [[s * 1.0, yg + 0.3, -0.25], [s * 1.0, yg + 3.6, -0.25]], 0.06, 4)));
    } else if (m === 'water') {
      parts.push(turn('shell', 'accent', [[yg - 0.2, 0.5], [yg + 0.4, 1.05], [yg + 1.2, 1.0], [yg + 1.8, 0.35]], 8, [true, true], 0.5, 0, -0.9));
      parts.push(tube('coral', 'accent2', [[1.0, yg + 0.6, -0.3], [1.5, yg + 1.6, -0.3], [1.5, yg + 2.4, -0.3]], t => 0.22 * (1 - 0.5 * t), 5));
      parts.push(tube('coral2', 'accent2', [[1.5, yg + 1.6, -0.3], [2.3, yg + 2.2, -0.3]], t => 0.16 * (1 - 0.5 * t), 5));
    } else if (m === 'spirit' || m === 'fire') {
      // 刃の両面の光る筋は score の芯で出す(ここでは何もしない)
    } else if (m === 'flower') {
      for (let q = 0; q < 5; q++) {
        const a = q / 5 * Math.PI * 2 + Math.PI / 2, c = [0, yg + 0.9, -0.75 * k - 0.05];
        parts.push(tube('petal' + q, 'accent', [c, [c[0] + Math.cos(a) * 0.55, c[1] + Math.sin(a) * 0.55, c[2] - 0.05], [c[0] + Math.cos(a) * 1.05, c[1] + Math.sin(a) * 1.05, c[2] - 0.1]],
          t => [0.12 + 0.3 * Math.sin(Math.PI * t), 0.06], 6, [true, true]));
      }
      parts.push(turn('flower_eye', 'accent2', [[yg + 0.65, 0.02], [yg + 0.9, 0.3], [yg + 1.15, 0.02]], 6, [false, false], 0.5, 0, -0.95 * k));
    } else if (m === 'feather') {
      parts.push(tube('cord', 'accent2', [[0, yg - 3.5, 0], [0.2, yg - 4.6, 0]], 0.12, 5));
      [-1, 0, 1].forEach((s, i) => {
        const r = s * 22.5 * Math.PI / 180, p0 = [0.2, yg - 4.4, 0];
        const d = [Math.sin(r), -Math.cos(r), 0];
        parts.push(tube('feather' + i, 'accent', [p0, add(p0, d, 1.6), add(p0, d, 3.6)], t => [0.05 + 0.42 * Math.sin(Math.PI * Math.min(1, t * 1.15)), 0.05], 6, [true, true]));
      });
    } else if (m === 'fur') {
      parts.push(turn('fur', 'accent', [[yg - 2.5, 0.65], [yg - 2.3, 0.9], [yg - 0.8, 0.95], [yg - 0.5, 0.7]], 8, [true, true]));
      [-1, 1].forEach(s => parts.push(spike('tooth' + s, 'bone', [s * 2.2 * k, yg + 0.5, -0.1], [s * 0.3, 1, 0], 1.6, 0.32, 5)));
    } else if (m === 'miner') {
      [3.5, 1.5].forEach((d, i) => parts.push(turn('mband' + i, 'accent', [[yg - d, 0.62], [yg - d + 0.05, 0.7], [yg - d + 0.55, 0.7], [yg - d + 0.6, 0.62]], 8, [false, false])));
    }
  }

  // ------------------------------------------------------------------ 刃の形(gen_gear3d の sword_segs / dagger_segs と同じ数)
  function swordSegs(p, ls, ws) {
    const T = (n, f) => Array.from({length: n}, (_, k) => f(k));
    switch (p) {
      case 'long': return [[2 * ws, 2], [3 * ws, 13 * ls], [2.5 * ws, 2], [2 * ws, 1.5], [1, 1.5]];
      case 'broad': return [[4 * ws, 12 * ls], [3.5 * ws, 2], [2.5, 1.5], [1, 1]];
      case 'falchion': return [[3 * ws, 4 * ls], [3.5 * ws, 4 * ls], [4 * ws, 4 * ls], [4.5 * ws, 2, 0.25], [4 * ws, 1.5, 0.5], [3, 1.5, 0.75], [1.5, 1, 1]];
      case 'scimitar': return T(8, k => [3 * ws, 2 * ls, 0.035 * k * k]).concat([[2.5, 1.5, 2.2], [1.5, 1, 2.6]]);
      case 'leaf': return [[2, 2], [3 * ws, 3 * ls], [4 * ws, 4 * ls], [4.5 * ws, 3 * ls], [3.5 * ws, 2.5], [2.5, 2], [1.5, 1.5], [1, 1]];
      case 'estoc': return [[1.5, 18 * ls], [1.2, 2], [1, 2]];
      case 'cleaver': return [[5 * ws, 10 * ls], [5.5 * ws, 3], [5 * ws, 1.5], [3, 1]];
      case 'flamberge': return T(8, k => [3 * ws, 2 * ls, k % 2 ? 0.4 : -0.4]).concat([[2, 1.5], [1, 1.5]]);
      case 'tapered': return T(8, k => [Math.max(1, 3.6 * ws * (1 - k / 8) + k / 8), 2.2 * ls]).concat([[1, 1]]);
      case 'xiphos': return [[3 * ws, 3 * ls], [2.4 * ws, 4 * ls], [3.4 * ws, 4 * ls], [4 * ws, 3 * ls], [3 * ws, 2], [1.5, 1.5], [1, 1]];
      case 'kopis': return [[2.5 * ws, 4 * ls], [3 * ws, 4 * ls, -0.3], [3.6 * ws, 3 * ls, -0.8], [4.2 * ws, 2, -1.3], [3, 1.5, -1.6], [1.5, 1, -1.8]];
      case 'khopesh': return [[2.5 * ws, 6 * ls], [3 * ws, 2, 0.5], [3 * ws, 2, 1.5], [3 * ws, 2, 2.8], [2.5, 1.5, 3.8], [1.5, 1, 4.4]];
      case 'katana': return T(10, k => [2.2 * ws, 2 * ls, 0.014 * k * k]).concat([[1.6, 1.2, 1.5], [1, 1, 1.6]]);
      case 'sawback': case 'serrated': return [[3 * ws, 14 * ls], [2.5 * ws, 2], [1.5, 1.5], [1, 1]];
      case 'forked': return [[3 * ws, 15 * ls]];
      case 'gemblade': return [[2 * ws, 2], [3 * ws, 6 * ls], [3.5 * ws, 4 * ls], [2.5 * ws, 3], [1.5, 2], [1, 1]];
      case 'boneblade': return [[3 * ws, 4 * ls], [2.5 * ws, 3 * ls, 0.3], [3.2 * ws, 3 * ls, -0.2], [2.4 * ws, 3 * ls, 0.3], [1.8, 2], [1, 1.5]];
    }
    return [[3, 14], [1, 2]];
  }
  function daggerSegs(p, ls) {
    switch (p) {
      case 'double': return [[2.5, 4 * ls], [2, 2], [1.5, 1.5], [1, 1]];
      case 'hunting': return [[2, 3 * ls], [2.5, 2, 0.25], [2.5, 1.5, 0.5], [2, 1.5, 0.85], [1, 1, 1.25]];
      case 'kris': return Array.from({length: 5}, (_, k) => [2.2, 1.5 * ls, k % 2 ? 0.45 : -0.45]).concat([[1.5, 1], [1, 1]]);
      case 'stiletto': return [[1.2, 7 * ls], [1, 1.5]];
      case 'leafd': return [[1.5, 1.5], [2.5, 2 * ls], [3, 2 * ls], [2.2, 1.5], [1.2, 1.5]];
      case 'broadd': return [[3.5, 5 * ls], [3, 1.5], [1.5, 1]];
      case 'tanto': return [[2.2, 6 * ls], [2.2, 1, 0.3], [1.2, 1.2, 0.6]];
      case 'karambit': return [[2, 2], [2.2, 1.5, -0.4], [2.2, 1.5, -1.0], [2, 1.2, -1.8], [1.4, 1, -2.6], [1, 0.8, -3.2]];
      case 'cinquedea': return [[5, 2], [4.2, 2 * ls], [3.4, 2 * ls], [2.4, 1.5], [1.2, 1.5]];
      case 'parrying': return [[2, 5 * ls], [1.6, 1.5], [1, 1]];
      case 'needle': return [[1, 8 * ls], [0.8, 1.5]];
      case 'cleaverd': return [[3.5, 4 * ls], [4, 1.5], [3.6, 1], [2, 0.8]];
    }
    return [[2, 5], [1, 1]];
  }
  const BACKED = ['cleaver', 'falchion', 'hunting', 'cleaverd', 'tanto'];
  const coreOf = w => ({fuller: 'darksteel', glow: 'crystal', twotone: 'brass', inlay: 'brass', shape: 'core'})[w.score];

  // 刃の飾り(gen_gear3d.blade_extras)
  function extras(parts, p, B, mat) {
    const P = B.P;
    if (p === 'serrated' || p === 'sawback') {
      let y = P.pts[0][1] + 1, q = 0;
      while (y < B.yEnd - 3) {
        const s = p === 'sawback' ? 1 : (q % 2 ? 1 : -1);
        const x = P.dxAt(y) + s * P.wAt(y) * K / 2;
        parts.push(spike('tooth' + q, mat, [x - s * 0.1, y, 0], [s, 0.7, 0], 0.7, 0.32, 4, 0.08));
        y += p === 'sawback' ? 1.6 : 1.2;
        q++;
      }
    }
  }

  MW.swordL = function (w) {
    clear();
    const parts = [], p = w.sword;
    let y = pommel(parts, w.spommel, 0);
    y = grip(parts, w.sgrip, y, 5 + (['cleaver', 'flamberge', 'katana'].includes(p) ? 2 : 1), 0.75 * K);
    const yg = y;
    y = guard(parts, w.sguard, y, w.sgw);
    const gem = p === 'gemblade';
    const mat = gem ? 'crystal' : (p === 'boneblade' ? 'bone' : 'steel');
    const core = gem ? null : coreOf(w);
    const B = segBlade('blade', swordSegs(p, w.slen, w.swid), y - 0.05, {mat, core, thick: gem ? 0.3 : 0.2, fuller: w.score === 'fuller' || w.score === 'shape', back: BACKED.includes(p)});
    parts.push(B.part);
    if (gem) parts.push(segBlade('blade_core', swordSegs(p, w.slen, w.swid * 0.45).slice(0, -1), y + 0.4, {mat: 'brass', thick: 0.34}).part);
    extras(parts, p, B, mat);
    motif(parts, w.motif, yg, B.yEnd, 'sword');
    group('sword', parts);
    Canvas.updateAll();
    return parts.length;
  };

  MW.daggerL = function (w) {
    clear();
    const parts = [], p = w.dagger;
    let y = pommel(parts, w.dpommel, 0) - 0.5 * K;
    y = grip(parts, w.dgrip, y, 4, 0.65 * K);
    const yg = y;
    y = guard(parts, w.dguard, y, 5);
    const B = segBlade('blade', daggerSegs(p, w.dlen), y - 0.05, {thick: 0.2, back: BACKED.includes(p), core: w.score === 'shape' ? 'core' : undefined});
    parts.push(B.part);
    if (p === 'parrying') [-1, 1].forEach(s => parts.push(spike('prong' + s, 'steel', [s * 1.6 * K, y, 0], [s * 0.38, 1, 0], 4.2, 0.4 * K, 4, 0.25)));
    motif(parts, w.motif, yg, B.yEnd, 'dagger');
    group('dagger', parts);
    Canvas.updateAll();
    return parts.length;
  };

  // 穂先(gen_gear3d.spear_head)。y は穂先の根元
  function head(parts, fam, y) {
    const k = K, sb = (name, segs, y0, o) => parts.push(segBlade(name, segs, y0, Object.assign({thick: 0.22}, o || {})).part);
    if (fam === 'winged') {
      bar(parts, 'wings', 'steel', y + 0.5, 2.75 * k, a => 1.0 * k * (1 - 0.6 * a), a => 0.9 * k * (1 - 0.5 * a), a => -0.5 * a * a, false);
      sb('head', [[2, 1], [3, 2], [4, 3], [3, 2], [2, 2], [1, 2]], y + 1);
    } else if (fam === 'leaf') {
      sb('head', [[1.5, 1], [3, 2], [4, 3], [4.5, 2], [3.5, 2], [2.5, 2], [1, 2]], y);
    } else if (fam === 'partisan') {
      bar(parts, 'wings', 'steel', y + 0.5, 3.5 * k, a => 1.0 * k * (1 - 0.3 * a), a => 0.9 * k * (1 - 0.4 * a), () => 0, false);
      [-1, 1].forEach(s => parts.push(spike('lug' + s, 'steel', [s * 3.3 * k, y + 0.6, 0], [s * 0.25, 1, 0], 2.8, 0.42 * k, 4, 0.2)));
      sb('head', [[3, 3], [2.5, 4], [2, 4], [1.5, 2], [1, 1.5]], y + 1);
    } else if (fam === 'glaive') {
      sb('head', Array.from({length: 6}, (_, q) => [3.5, 2, 0.1 * q * q]).concat([[2.5, 1.5, 4], [1, 1.5, 4.8]]), y, {back: true});
      parts.push(spike('spur', 'steel', [-0.9 * k, y + 0.8, 0], [-1, 0.6, 0], 1.8, 0.4 * k, 4, 0.2));
    } else if (fam === 'trident') {
      bar(parts, 'fork', 'steel', y + 0.6, 3.5 * k, a => 1.2 * k * (1 - 0.2 * a), a => 1.0 * k, a => 0.5 * a * a, false);
      [-3, 0, 3].forEach((x, i) => {
        const h = x === 0 ? 6 : 4.5, x0 = x * k;
        sb('tine' + i, [[1, h], [0.6, 1.2]], y + 1.0 + (x ? 0.4 : 0), {x0, thick: 0.28});
        parts.push(spike('barb' + i, 'steel', [x0 + (x <= 0 ? -0.15 : 0.15), y + 1.2 + h - 1.4, 0], [x <= 0 ? -0.6 : 0.6, -1, 0], 1.0, 0.25, 4, 0.15));
      });
    } else if (fam === 'harpoon') {
      sb('head', [[1.5, 3], [2.5, 2], [2, 1.5], [1, 1.5]], y);
      for (let q = 0; q < 2; q++) [-1, 1].forEach(s => parts.push(spike('barb' + q + s, 'steel', [s * 0.5 * k, y + 0.2 + q * 2, 0], [s * 0.6, -1, 0], 1.6, 0.35 * k, 4, 0.18)));
      parts.push(tube('rope', 'linen', [[0, y - 0.4, -0.75], [0.6, y - 3, -0.9], [0.3, y - 6, -0.85]], 0.16, 5));
    } else if (fam === 'pike') {
      sb('head', [[1.5, 5], [1.2, 2], [1, 2]], y);
    } else if (fam === 'ranseur') {
      sb('head', [[2, 4], [1.5, 3], [1, 2]], y);
      [-1, 1].forEach(s => parts.push(spike('fork' + s, 'steel', [s * 1.2 * k, y, 0], [s * 0.38, 1, 0], 4, 0.45 * k, 4, 0.2)));
    } else if (fam === 'halberd') {
      sb('head', [[1.5, 4], [1.2, 2], [1, 1.5]], y);
      const ax = [];
      for (let i = 0; i <= 8; i++) { const t = i / 8; ax.push([2.8 * k + 0.35 * Math.sin(Math.PI * t), y - 3.2 + 5.2 * t, 0]); }
      parts.push(edgeAlong('axe', ax, s => 4 * k * (0.75 + 0.25 * Math.sin(Math.PI * s)), s => 0.2, () => 0, 'steel', null, false));
      parts.push(spike('beak', 'steel', [-0.5 * k, y - 0.6, 0], [-1, -0.25, 0], 2.2, 0.45 * k, 4, 0.2));
    } else if (fam === 'bident') {
      bar(parts, 'fork', 'steel', y + 0.6, 2.5 * k, a => 1.2 * k * (1 - 0.2 * a), a => 1.0 * k, a => 0.4 * a * a, false);
      [-2, 2].forEach((x, i) => sb('tine' + i, [[1, 6], [0.6, 1.2]], y + 1.2, {x0: x * k, thick: 0.28}));
    } else if (fam === 'boar') {
      sb('head', [[3, 2], [4, 3], [3, 2], [1.5, 2], [1, 1]], y + 1.5);
      bar(parts, 'lugbar', 'darksteel', y + 0.5, 3 * k, () => 0.9 * k, () => 0.9 * k, () => 0, false);
    } else if (fam === 'naginata') {
      sb('head', Array.from({length: 7}, (_, q) => [2.4, 2, 0.05 * q * q]).concat([[1.6, 1.5, 2.2], [1, 1, 2.6]]), y, {back: true});
      parts.push(turn('habaki', 'brass', [[y - 0.8, 1.1 * k], [y - 0.7, 1.3 * k], [y - 0.1, 1.3 * k], [y, 1.1 * k]], 8, [true, true]));
    } else if (fam === 'flame') {
      sb('head', Array.from({length: 6}, (_, q) => [2.6, 1.5, q % 2 ? 0.5 : -0.5]).concat([[1.5, 1.5], [1, 1]]), y);
    } else if (fam === 'hook') {
      sb('head', [[1.5, 5], [1.2, 2], [1, 1.5]], y);
      const pts = [[0.4 * k, y + 1.4, 0], [1.6 * k, y + 1.3, 0], [2.6 * k, y + 1.8, 0], [3.0 * k, y + 3.0, 0], [2.8 * k, y + 4.0, 0]];
      parts.push(tube('hook', 'steel', pts, t => [0.5 * k * (1 - 0.9 * t), 0.25 * (1 - 0.6 * t)], 4, [true, true], 0));
    } else if (fam === 'crescent') {
      const arc = [];
      for (let i = 0; i <= 12; i++) { const a = Math.PI * (1.15 + 0.7 * i / 12); arc.push([Math.cos(a) * 3.6 * k, y + 4.0 + Math.sin(a) * 3.2, 0]); }
      parts.push(edgeAlong('moon', arc, s => 1.3 * k * (0.35 + 0.65 * Math.sin(Math.PI * s)), () => 0.2, () => 0, 'steel', null, false));
      sb('head', [[1.5, 3], [1, 1.5]], y + 1.2);
    }
  }

  MW.spearL = function (w) {
    clear();
    const parts = [], k = K;
    const b = w.butt;
    if (b === 'spike') parts.push(turn('butt', 'darksteel', [[0, 0.05], [1.2, 0.5 * k], [1.25, 0.9 * k], [2.5, 0.85 * k]], 8, [true, true]));
    else if (b === 'ball') {
      const prof = [];
      for (let i = 0; i <= 8; i++) { const a = -Math.PI / 2 + Math.PI * i / 8; prof.push([1.25 + Math.sin(a) * 1.25 * 0.9, Math.max(0.05, Math.cos(a) * 1.2 * k)]); }
      parts.push(turn('butt', 'brass', prof, 8, [true, true]));
    } else if (b === 'ring') {
      parts.push(turn('butt', 'darksteel', [[0, 0.6 * k], [0.15, 0.9 * k], [2.5, 0.85 * k]], 8, [true, true]));
      parts.push(turn('butt_ring', 'brass', [[1.6, 1.0 * k], [1.7, 1.2 * k], [2.1, 1.2 * k], [2.2, 1.0 * k]], 8, [false, false]));
    } else parts.push(turn('butt', 'darksteel', [[0, 0.55 * k], [0.25, 0.9 * k], [2.5, 0.85 * k]], 8, [true, true]));
    const L = w.shaft + (['pike', 'naginata'].includes(w.spear) ? 6 : 0);
    const R = 0.62;
    const shaft = [];
    for (let i = 0; i <= 10; i++) shaft.push([2.4 + (L + 0.2) * i / 10, R * (1 - 0.08 * i / 10)]);
    parts.push(turn('shaft', 'ash', shaft, 8, [false, false]));
    const yw = 2.5 + L * 0.35;
    parts.push(turn('wrap', 'leather', [[yw, R], [yw + 0.1, R + 0.08], [yw + 4.9, R + 0.08], [yw + 5, R]], 8, [false, false]));
    for (let q = 0; q < w.bands; q++) { const yb = 2.5 + L * (0.2 + 0.25 * q); parts.push(turn('band' + q, 'brass', [[yb, R], [yb + 0.1, R + 0.12], [yb + 0.7, R + 0.12], [yb + 0.8, R]], 8, [false, false])); }
    let y = 2.5 + L;
    parts.push(turn('socket', 'darksteel', [[y, 0.95 * k * 1.15], [y + 0.15, 1.0 * k * 1.25], [y + 2.2, 0.8 * k * 1.15], [y + 3, 0.6 * k]], 8, [true, true]));
    parts.push(turn('socket_ring', 'brass', [[y + 0.2, 1.3 * k], [y + 0.3, 1.45 * k], [y + 0.7, 1.45 * k], [y + 0.8, 1.3 * k]], 8, [false, false]));
    if (w.tassel) {
      const prof = [];
      for (let i = 0; i <= 8; i++) { const s = i / 8; prof.push([y - 4.5 + 4.6 * s, (0.75 + 0.75 * Math.sin(Math.PI * Math.min(1, (1 - s) * 1.1) * 0.55)) * k * 1.5 * (i % 2 ? 1.05 : 0.95)]); }
      prof[prof.length - 1][1] = 0.7;
      parts.push(turn('tassel', 'linen', prof, 8, [true, true]));
    }
    y += 3;
    head(parts, w.spear, y - 0.05);
    motif(parts, w.motif, y - 2, y + 8, 'spear');
    group('spear', parts);
    Canvas.updateAll();
    return parts.length;
  };

  // ------------------------------------------------------------------ 共通の形(依頼者の指示 2026-12-07「同じ形を色とか意匠とか変えて使い回す」)
  // 刃の型ごとに 1 つ。鍔・柄頭は型ごとに決める。握りは巻き(色は見た目ごと)、刃の芯は 'core' の列(色と模様は見た目ごと)
  const SWORD_FIT = {long: ['cross', 'gem'], broad: ['cross', 'block'], falchion: ['down', 'disc'], scimitar: ['crescent', 'tassel'],
    leaf: ['wing', 'gem'], estoc: ['ring', 'orb'], cleaver: ['bar', 'ring'], flamberge: ['spiked', 'spike'], tapered: ['down', 'pyramid'],
    sawback: ['bar', 'block'], xiphos: ['bar', 'disc'], kopis: ['crescent', 'orb'], forked: ['cross', 'spike'], khopesh: ['none', 'ring'],
    serrated: ['spiked', 'spike'], gemblade: ['claw', 'gem'], boneblade: ['none', 'fang'], katana: ['disc', 'block']};
  const DAGGER_FIT = {double: ['cross', 'block'], hunting: ['bar', 'orb'], kris: ['crescent', 'tassel'], stiletto: ['disc', 'spike'],
    leafd: ['wing', 'gem'], broadd: ['bar', 'disc'], tanto: ['disc', 'block'], karambit: ['none', 'ring'], cinquedea: ['down', 'pyramid'],
    parrying: ['cross', 'orb'], needle: ['ring', 'gem'], cleaverd: ['bar', 'fang']};
  const BUTT = {pike: 'spike', harpoon: 'spike', winged: 'spike', ranseur: 'spike', hook: 'spike', partisan: 'ball', trident: 'ball',
    crescent: 'ball', leaf: 'ball', glaive: 'ring', naginata: 'ring', halberd: 'ring', bident: 'ring', boar: 'ring', flame: 'ring'};
  const TASSEL = ['leaf', 'winged', 'naginata', 'partisan', 'flame'];
  MW.SHAPES = {sword: Object.keys(SWORD_FIT), dagger: Object.keys(DAGGER_FIT), spear: Object.keys(BUTT)};
  MW.swordS = p => MW.swordL({sword: p, sguard: SWORD_FIT[p][0], spommel: SWORD_FIT[p][1], sgrip: 'wrap', score: 'shape', slen: 1, swid: 1, sgw: 9});
  MW.daggerS = p => MW.daggerL({dagger: p, dguard: DAGGER_FIT[p][0], dpommel: DAGGER_FIT[p][1], dgrip: 'wrap', dlen: 1, score: 'shape'});
  MW.spearS = p => MW.spearL({spear: p, butt: BUTT[p], tassel: TASSEL.includes(p), shaft: 34, bands: 2});
  // 専用の形(weapons_unique.js)が使う部品
  MW.LK = {K, add, nrm, sweep, tube, turn, spike, edgeAlong, segBlade, bar, collar, grip, pommel, guard, head, swordSegs, daggerSegs, coreOf};
  return ['swordL', 'daggerL', 'spearL', 'swordS', 'daggerS', 'spearS'];
})();
