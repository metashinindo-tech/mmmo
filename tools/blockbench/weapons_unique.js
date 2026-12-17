// レイドの固有武器と生産品の専用の剣・槍・短剣(依頼者の指示 2026-12-08「レイドと生産品は専用の形作ってみて」)。
// weapons.js → weapons_look.js の後に流す。部品は weapons_look.js の MW.LK。素材の列は weapons_look と同じ
// (steel 刃、darksteel 二の金属、brass 飾りの金属、leather 革、walnut 握りの木、ash 柄の木、linen 布、crystal 宝石、bone 骨・角、core 刃の芯、accent 差し色)。
// レイドの形はボスの体から取る(tools/gen_raid_gear.py の説明と同じ考え方): 竜の翼膜と牙、羊の巻き角と星、梟の風切羽と鉤爪、
// 巨像の段々と硬貨と金継ぎ、飛竜の氷晶と封印の鍵、鯨の骨と尾びれと銛。生産品は gen_gear3d.FIXED_WEAPONS の組をそのまま MW.swordL などで組む。
(function () {
  const {group, clear} = MW;
  const {K, add, nrm, tube, turn, spike, edgeAlong, segBlade, bar, grip, pommel, guard, head} = MW.LK;
  const ring = (parts, name, mat, y, r, h) => parts.push(turn(name, mat, [[y, r * 0.85], [y + 0.1, r], [y + h - 0.1, r], [y + h, r * 0.85]], 8, [true, true]));
  // 刃の縁の歯(both: 両側に交互、step: 間)
  function teeth(parts, B, mat, both, step, len, r) {
    const P = B.P;
    let y = P.pts[0][1] + 1.2, q = 0;
    while (y < B.yEnd - 3) {
      const s = both ? (q % 2 ? 1 : -1) : 1;
      const x = P.dxAt(y) + s * P.wAt(y) * K / 2;
      parts.push(spike('tooth' + q, mat, [x - s * 0.1, y, 0], [s, 0.8, 0], len || 0.8, r || 0.34, 4, 0.08));
      y += step || 1.4;
      q++;
    }
  }
  // 平たい羽根・膜(道に沿った薄い板。w: 幅)
  const flat = (name, mat, pts, w) => tube(name, mat, pts, t => [w * Math.sin(Math.PI * Math.min(1, 0.1 + t * 0.95)) + 0.04, 0.06], 6, [true, true]);
  // 渦巻きの角(s: 左右、c: 中心、r0: 半径、turns: 巻き、th: 太さ)
  function curl(parts, name, mat, s, c, r0, turns, th) {
    const pts = [];
    for (let i = 0; i <= 18; i++) {
      const t = i / 18, a = Math.PI - t * turns * Math.PI * 2, r = r0 * (1 - 0.6 * t);
      pts.push([c[0] + s * Math.cos(a) * r, c[1] + Math.sin(a) * r, (c[2] || 0) + 0.3 * t]);
    }
    parts.push(tube(name, mat, pts, t => th * (1 - 0.7 * t) + 0.06, 6, [true, true]));
  }

  // 剣の骨組み: 柄頭 → 握り → 鍔 → 刃 → 飾り
  function sword(o) {
    clear();
    const parts = [];
    let y = o.pommel(parts);
    y = grip(parts, o.grip || 'leather', y, o.glen || 6, 0.75 * K);
    const yg = y;
    y = o.guard(parts, y);
    if (o.custom) o.custom(parts, y);
    else {
      const B = segBlade('blade', o.segs, y - 0.05, {mat: o.mat || 'steel', core: o.core === undefined ? 'core' : o.core, thick: o.thick || 0.22, fuller: o.fuller, back: o.back});
      parts.push(B.part);
      if (o.extra) o.extra(parts, B, yg, y);
    }
    group(o.name || 'sword', parts);
    Canvas.updateAll();
    return parts.length;
  }
  const dagger = o => sword(Object.assign({glen: 4, name: 'dagger'}, o));
  // 槍: 柄は MW.spearL(穂先なし)、穂先は f(parts, y)
  function spear(o, f) {
    MW.spearL(Object.assign({spear: 'none', butt: 'spike', tassel: false, shaft: 34, bands: 2}, o));
    const parts = [];
    f(parts, 2.5 + (o.shaft || 34) + 3 - 0.05);
    group('spear_head', parts);
    Canvas.updateAll();
    return parts.length;
  }

  const U = {};
  // ------------------------------------------------------------------ 火口の竜: 黒い鱗の鋼・熔岩の芯・赤い翼膜の鍔・牙と爪
  function dragonWings(parts, yg, sc) {
    [-1, 1].forEach(s => {
      const arm = [], mem = [];
      for (let i = 0; i <= 6; i++) {
        const t = i / 6;
        arm.push([s * (0.7 + 3.6 * t) * sc, yg + (0.7 + 2.8 * t * t) * sc, -0.1]);
        mem.push([s * (0.9 + 3.0 * t) * sc, yg + (0.3 + 1.9 * t * t) * sc, 0]);
      }
      parts.push(tube('wing_arm' + s, 'bone', arm, t => 0.3 * (1 - 0.6 * t) * sc + 0.05, 6));
      parts.push(edgeAlong('membrane' + s, mem, t => (0.3 + 1.3 * Math.sin(Math.PI * t)) * sc, () => 0.08, () => 0, 'accent', null, false));
      parts.push(spike('wing_claw' + s, 'darksteel', arm[6], [s * 0.6, 1, 0], 1.1 * sc, 0.22 * sc, 4));
    });
  }
  U.crater_dragon = {
    sword: () => sword({
      pommel: p => { p.push(spike('fang', 'bone', [0, 1.2, 0], [0, -1, 0], 2.0, 0.55, 5)); ring(p, 'pcap', 'darksteel', 1.0, 0.75, 0.8); return 1.8; },
      guard: (p, y) => { ring(p, 'gbase', 'darksteel', y, 1.2 * K, 1.3); dragonWings(p, y, 1); return y + 1.3; },
      segs: [[3.4, 3], [4, 5], [4.4, 4], [3.8, 2.5], [2.6, 1.5], [1.2, 1.5]], fuller: true,
      extra: (p, B) => teeth(p, B, 'steel', true, 1.3, 0.9, 0.36),
    }),
    spear: () => spear({butt: 'spike', bands: 2}, (p, y) => {
      p.push(segBlade('head', [[2, 1.5], [3.4, 2.5], [4.4, 3], [3.6, 2.5], [2.2, 2], [1, 1.5]], y + 0.4, {core: 'core', thick: 0.24}).part);
      [-1, 1].forEach(s => p.push(tube('horn' + s, 'bone', [[s * 0.7, y + 0.6, 0], [s * 1.6, y - 0.2, 0], [s * 2.4, y - 1.8, 0.1], [s * 2.6, y - 3.6, 0.2]], t => 0.42 * (1 - 0.8 * t) + 0.04, 6)));
      dragonWings(p, y - 0.6, 0.6);
    }),
    dagger: () => dagger({
      pommel: p => pommel(p, 'fang', 0) - 0.5 * K,
      guard: (p, y) => guard(p, 'claw', y, 5),
      segs: [[2.4, 2], [2.4, 1.5, 0.4], [2.2, 1.5, 1.0], [1.8, 1.2, 1.8], [1.2, 1, 2.6], [0.8, 0.8, 3.2]], mat: 'bone', back: true,
    }),
  };
  // ------------------------------------------------------------------ 星降りの大角羊: 夜色の鋼・星の水晶・巻いた角の鍔・羊毛
  const studs = (p, B, n) => {
    for (let q = 0; q < n; q++) {
      const y = B.P.pts[0][1] + 2.5 + q * 3.2, x = B.P.dxAt(y);
      [-1, 1].forEach(s => p.push(turn('star' + q + s, 'crystal', [[y - 0.45, 0.02], [y, 0.32], [y + 0.45, 0.02]], 4, [false, false], 0, x, s * 0.16)));
    }
  };
  U.star_ram = {
    sword: () => sword({
      pommel: p => { const y = pommel(p, 'orb', 0); [[1, 0], [-1, 0], [0, -1]].forEach(([dx, dy], i) => p.push(spike('pstar' + i, 'crystal', [0, 0.9, 0], [dx, dy, 0], 1.3, 0.28, 4))); return y; },
      grip: 'cloth',
      guard: (p, y) => { bar(p, 'gbar', 'darksteel', y + 0.5, 1.4 * K, () => 1.0 * K, () => 1.3 * K, () => 0, false); [-1, 1].forEach(s => curl(p, 'horn' + s, 'bone', s, [s * 2.3, y + 1.2, 0], 1.6, 1.15, 0.5)); return y + 1.1; },
      segs: [[2.6, 2], [3, 12], [2.6, 2], [2, 1.5], [1, 1.5]], fuller: true,
      extra: (p, B) => studs(p, B, 4),
    }),
    spear: () => spear({butt: 'ball', bands: 1, tassel: true}, (p, y) => {
      p.push(segBlade('head', [[1.8, 1], [2.6, 3], [2.2, 3], [1.6, 2], [1, 1.5]], y + 0.4, {core: 'core', thick: 0.22}).part);
      [-1, 1].forEach(s => curl(p, 'horn' + s, 'bone', s, [s * 1.7, y + 0.2, 0], 1.2, 1.1, 0.4));
      p.push(turn('star', 'crystal', [[y - 1.6, 0.02], [y - 0.9, 0.6], [y - 0.2, 0.02]], 4, [false, false], 0, 0, -0.75));
    }),
    dagger: () => dagger({
      pommel: p => pommel(p, 'gem', 0) - 0.5 * K, grip: 'cloth',
      guard: (p, y) => guard(p, 'disc', y, 5),
      segs: [[2.4, 2], [2.2, 1.5, 0.3], [2, 1.5, 0.8], [1.6, 1.2, 1.4], [1, 1, 2.0]], mat: 'bone',
      extra: (p, B) => studs(p, B, 1),
    }),
  };
  // ------------------------------------------------------------------ 仮面の大梟: 縞の風切羽の鍔・黒い鉤爪・琥珀の玉
  function owlWing(parts, s, x0, y0, sc, n) {
    for (let q = 0; q < n; q++) {
      const a = (70 - q * (100 / (n - 1))) * Math.PI / 180, len = (2.6 + 1.3 * Math.sin(Math.PI * q / (n - 1))) * sc;
      const d = [s * Math.cos(a), Math.sin(a), 0], p0 = [s * x0, y0, -0.05 * q];
      parts.push(flat('feather' + s + q, q % 2 ? 'accent' : 'linen', [p0, add(p0, d, len * 0.5), add(p0, d, len)], 0.42 * sc));
    }
  }
  const talons = (parts, y, r, n, dir) => {
    for (let q = 0; q < n; q++) {
      const a = q / n * Math.PI * 2, c = [Math.cos(a) * r, y, Math.sin(a) * r];
      parts.push(tube('talon' + q, 'darksteel', [c, [c[0] * 1.35, y + dir * 0.7, c[2] * 1.35], [c[0] * 1.1, y + dir * 1.4, c[2] * 1.1]], t => 0.22 * (1 - 0.8 * t) + 0.03, 5));
    }
  };
  U.mask_owl = {
    sword: () => sword({
      pommel: p => { p.push(turn('amber', 'crystal', [[0.1, 0.1], [0.4, 0.7], [1.0, 0.85], [1.6, 0.7], [1.9, 0.1]], 8, [true, true])); talons(p, 2.1, 0.55, 3, -1); ring(p, 'pcap', 'darksteel', 1.8, 0.6, 0.6); return 2.4; },
      guard: (p, y) => { ring(p, 'gbase', 'darksteel', y, 1.1 * K, 1.1); [-1, 1].forEach(s => owlWing(p, s, 0.6, y + 0.6, 1, 5)); return y + 1.1; },
      segs: [[2.6, 4], [2.8, 4, 0.1], [2.8, 4, 0.35], [2.6, 2, 0.7], [1.6, 1.5, 1.0], [1, 1, 1.2]], back: true,
    }),
    spear: () => spear({butt: 'ring', bands: 2}, (p, y) => {
      p.push(segBlade('head', [[1.5, 1], [3, 2], [3.8, 3], [3, 2], [1.8, 2], [1, 1.5]], y + 0.3, {core: 'core', thick: 0.22}).part);
      talons(p, y - 0.2, 0.5, 3, 1);
      [-1, 1].forEach(s => owlWing(p, s, 0.5, y - 1.2, 0.75, 4));
    }),
    dagger: () => dagger({
      pommel: p => pommel(p, 'orb', 0) - 0.5 * K,
      guard: (p, y) => { ring(p, 'gbase', 'darksteel', y, 1.0 * K, 0.8); [-1, 1].forEach(s => owlWing(p, s, 0.5, y + 0.4, 0.6, 3)); return y + 0.8; },
      segs: [[2.2, 2], [2.0, 1.5, -0.4], [1.8, 1.5, -1.0], [1.4, 1.2, -1.8], [0.8, 1, -2.5]], mat: 'darksteel', core: null, back: true,
    }),
  };
  // ------------------------------------------------------------------ 願いの大器の巨像: 段々の鍔・砂色の鋼に金の芯・硬貨の柄頭・金継ぎ
  const coin = (parts, name, c, r) => parts.push(tube(name, 'brass', [[c[0], c[1], c[2] - 0.22], [c[0], c[1], c[2] + 0.22]], r, 12));
  const steps = (parts, y, ws) => { ws.forEach((w, i) => bar(parts, 'step' + i, i % 2 ? 'brass' : 'bone', y + 0.35 + i * 0.7, w * K / 2, () => 0.7, () => (1.9 - 0.3 * i) * K, () => 0, false)); return y + ws.length * 0.7; };
  function kintsugi(parts, B, n) {
    for (let q = 0; q < n; q++) {
      const y0 = B.P.pts[0][1] + 1.5 + q * 2.8, pts = [];
      for (let i = 0; i <= 4; i++) { const y = y0 + i * 0.5, x = B.P.dxAt(y) + (i % 2 ? 0.35 : -0.35) * B.P.wAt(y) * K * 0.6 * (q % 2 ? 1 : -1); pts.push([x, y, 0]); }
      [-1, 1].forEach(s => parts.push(tube('gold' + q + s, 'brass', pts.map(p => [p[0], p[1], s * 0.12]), 0.07, 4)));
    }
  }
  U.vessel_colossus = {
    sword: () => sword({
      pommel: p => { coin(p, 'coin', [0, 1.2, 0], 1.2); return 2.3; },
      grip: 'cloth',
      guard: (p, y) => steps(p, y, [6.4, 4.6, 2.8]),
      segs: [[4, 10], [3.6, 3], [2.6, 2], [1, 1.5]], fuller: true,
    }),
    spear: () => spear({butt: 'ball', bands: 3, tassel: true}, (p, y) => {
      [1.5, 1.2, 0.9].forEach((r, i) => ring(p, 'step' + i, i % 2 ? 'brass' : 'bone', y - 0.4 + i * 0.6, r, 0.6));
      p.push(segBlade('head', [[3, 2], [3.6, 3], [3, 3], [2, 2], [1, 1.5]], y + 1.4, {core: 'core', thick: 0.24}).part);
      [-1, 1].forEach(s => { p.push(tube('cord' + s, 'linen', [[s * 0.7, y - 0.6, 0], [s * 1.2, y - 2.2, 0]], 0.08, 4)); coin(p, 'coin' + s, [s * 1.2, y - 2.9, 0], 0.7); });
    }),
    dagger: () => dagger({
      pommel: p => { coin(p, 'coin', [0, 0.9, 0], 0.95); return 1.8; },
      guard: (p, y) => steps(p, y, [4.6, 3.0]),
      segs: [[3, 5], [2.6, 1.5], [1.4, 1]],
      extra: (p, B) => kintsugi(p, B, 2),
    }),
  };
  // ------------------------------------------------------------------ 氷晶の飛竜: 白い鱗・氷晶の板の翼・封印の鍵・氷柱
  function iceWing(parts, s, y, sc) {
    [15, 38, 60, 80].forEach((deg, q) => {
      const a = deg * Math.PI / 180;
      parts.push(spike('shard' + s + q, 'crystal', [s * 0.6, y, 0], [s * Math.cos(a), Math.sin(a), 0], (2.0 + q * 0.5) * sc, 0.42 * sc, 4, 0.16));
    });
  }
  function keyRing(parts, c, r) {
    const pts = [];
    for (let i = 0; i <= 16; i++) { const a = i / 16 * Math.PI * 2; pts.push([c[0] + Math.cos(a) * r, c[1] + Math.sin(a) * r, 0]); }
    parts.push(tube('key_ring', 'brass', pts, 0.28, 6, [false, false]));
  }
  U.frost_wyvern = {
    sword: () => sword({
      pommel: p => { keyRing(p, [0, 1.2, 0], 1.0); ring(p, 'pcap', 'darksteel', 2.2, 0.6, 0.5); return 2.7; },
      guard: (p, y) => { ring(p, 'gbase', 'darksteel', y, 1.15 * K, 1.0); [-1, 1].forEach(s => iceWing(p, s, y + 0.5, 1)); return y + 1.0; },
      segs: [[2.8, 3], [3.2, 10], [2.8, 2], [1.8, 1.5], [1, 1.5]], fuller: true,
      extra: (p, B) => [-1, 1].forEach(s => p.push(spike('frost' + s, 'crystal', [B.P.dxAt(B.P.pts[0][1] + 3) + s * 0.9, B.P.pts[0][1] + 3, 0], [s * 0.5, 1, 0], 1.6, 0.3, 4))),
    }),
    spear: () => spear({butt: 'ring', bands: 2}, (p, y) => {
      p.push(segBlade('head', [[1.6, 5], [1.2, 2], [1, 1.5]], y + 0.3, {core: 'core', thick: 0.24}).part);
      // 鍵の歯(片側)
      const bx = 0.7, sq = (name, x0, x1, y0, y1) => p.push(MW.LK.tube(name, 'brass', [[x0, (y0 + y1) / 2, 0], [x1, (y0 + y1) / 2, 0]], [Math.abs(y1 - y0) / 2, 0.22], 4, [true, true], 0.5));
      sq('bit0', bx, bx + 1.9, y + 0.6, y + 1.2);
      sq('bit1', bx + 1.3, bx + 1.9, y + 1.2, y + 2.4);
      sq('bit2', bx, bx + 1.2, y + 2.2, y + 2.7);
      keyRing(p, [0, y - 1.4, 0], 0.9);
    }),
    dagger: () => dagger({
      pommel: p => pommel(p, 'gem', 0) - 0.5 * K,
      guard: (p, y) => { ring(p, 'gbase', 'darksteel', y, 1.0 * K, 0.8); [-1, 1].forEach(s => iceWing(p, s, y + 0.4, 0.55)); return y + 0.8; },
      custom: (p, y) => {   // 刃の代わりに氷柱(六角の錐、少しいびつ)
        const prof = [];
        for (let i = 0; i <= 8; i++) { const t = i / 8; prof.push([y + 8 * t, Math.max(0.03, 1.05 * (1 - t) ** 1.2 * (i % 2 ? 0.9 : 1.0))]); }
        p.push(turn('icicle', 'crystal', prof, 6, [true, false], 0));
      },
    }),
  };
  // ------------------------------------------------------------------ 恨みの鯨: 鯨の骨・暗い皮の尾びれ・錆びた銛と縄
  function fluke(parts, y, sc, up) {
    const pts = [[-2.6, 0.8], [-1.3, 0.2], [0, 0], [1.3, 0.2], [2.6, 0.8]].map(([x, d]) => [x * sc, y + up * d * sc, 0]);
    parts.push(edgeAlong('fluke', pts, t => (0.35 + 1.1 * Math.sin(Math.PI * Math.abs(t - 0.5) * 1.6 + 0.3)) * sc, () => 0.14, () => 0, 'accent', null, false));
  }
  U.grudge_whale = {
    sword: () => sword({
      pommel: p => { fluke(p, 1.0, 1, -1); ring(p, 'pcap', 'darksteel', 1.0, 0.6, 0.6); return 1.6; },
      guard: (p, y) => { bar(p, 'guard', 'bone', y + 0.6, 2.8 * K, a => 1.2 * K * (1 - 0.3 * a), a => 1.6 * K * (1 - 0.3 * a), a => -0.5 * a * a, true); return y + 1.2; },
      segs: [[3.4, 4], [3.8, 4, 0.2], [3.6, 4, 0.5], [3, 2, 0.9], [2, 1.5, 1.2], [1, 1, 1.4]], mat: 'bone', back: true, thick: 0.3,
    }),
    spear: () => spear({butt: 'spike', bands: 0}, (p, y) => {
      head(p, 'harpoon', y);
      const pts = [];
      for (let i = 0; i <= 40; i++) { const t = i / 40, a = t * Math.PI * 2 * 6; pts.push([Math.cos(a) * 0.72, y - 12 + 5 * t, Math.sin(a) * 0.72]); }
      p.push(tube('coil', 'linen', pts, 0.16, 5));
    }),
    dagger: () => dagger({
      pommel: p => pommel(p, 'block', 0) - 0.5 * K,
      guard: (p, y) => { bar(p, 'guard', 'darksteel', y + 0.4, 1.6 * K, () => 0.8 * K, () => 1.2 * K, () => 0, false); return y + 0.8; },
      custom: (p, y) => {   // 鯨の歯: 少し曲がった円錐
        const pts = [];
        for (let i = 0; i <= 8; i++) { const t = i / 8; pts.push([0.9 * t * t, y + 7 * t, 0]); }
        p.push(tube('tooth', 'bone', pts, t => [Math.max(0.04, 1.0 * K * 1.4 * (1 - t)), Math.max(0.04, 0.75 * K * 1.4 * (1 - t))], 8, [true, true]));
      },
    }),
  };

  // 見た目の id と武器の種類 → 組む。raid_<ボス> は上の専用の形、それ以外(craft_<地域>)は w の組で MW.swordL / spearL / daggerL
  MW.unique = function (id, kind, w) {
    const boss = id.startsWith('raid_') ? id.slice(5) : null;
    if (boss) return U[boss][kind]();
    const ww = Object.assign({}, w, {motif: null});
    return kind === 'sword' ? MW.swordL(ww) : kind === 'spear' ? MW.spearL(ww) : MW.daggerL(ww);
  };
  return Object.keys(U);
})();
