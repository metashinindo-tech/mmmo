"""CurseForge 用のモッドパック(zip)を作る(開発用の道具。jar に入れない)。

依頼者の決定 2026-12-17: CurseForge で出す。必須と推奨の MOD、軽量化の MOD、シェーダー(MMMO Shader)、リソースパック(Excalibur)をまとめる。
シェーダーは同梱して最初は無効(iris.properties の enableShaders=false)。

使い方: python tools/gen_modpack.py [--shader <MMMO-Shader.zip>] [--with-mmmo-jar] [--pack-version <版>] [--no-shader]
  --with-mmmo-jar: MMMO 本体を overrides/mods に入れる(MMMO を CurseForge に載せるまでの試し用。CurseForge には出せない:
                   載っていない MOD は承認済みの一覧の物しか入れられない)。載せた後は MMMO_PROJECT に projectID と fileID を書く。
出力: build/modpack/MMMO-<版>.zip(manifest.json・modlist.html・overrides/)

各ファイルの projectID と fileID は CurseForge の一覧で調べ、Curse Maven で落として中の modId と版を確かめた(2026-12-17)。
"""
import json
import shutil
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MC = "1.21.1"
NEOFORGE = "neoforge-21.1.265"
PACK_NAME = "MMMO"
AUTHOR = "metashinindo-tech"

# (名前, CurseForge の slug, projectID, fileID, 中の版, 役目)
FILES = [
    # 必須(MMMO の neoforge.mods.toml の required と、その前提)
    ("GeckoLib", "geckolib", 388172, 9939003, "4.9.6", "必須"),
    ("Epic Fight", "epic-fight-mod", 405076, 8175609, "21.17.3.1", "必須"),
    ("Iron's Spells 'n Spellbooks", "irons-spells-n-spellbooks", 855414, 10427295, "3.16.5", "必須"),
    ("Iron's Lib", "irons-lib", 1492763, 10346678, "2.5.0", "必須(Iron's Spells の前提)"),
    ("Player Animator", "playeranimator", 658587, 7389814, "2.0.4", "必須(Iron's Spells の前提)"),
    ("Curios API", "curios", 309927, 9806453, "9.6.1", "必須"),
    ("Handcrafted", "handcrafted", 538214, 6330030, "4.0.3", "必須"),
    ("Resourceful Lib", "resourceful-lib", 570073, 5973188, "3.0.12", "必須(Handcrafted の前提)"),
    # E20 Simply Tooltips(必須。クライアントだけ。2026-12-18)と前提(Curse Maven で落として modId と版を確かめた)
    ("Simply Tooltips", "simply-tooltips", 1475755, 8715141, "0.1.5", "必須(装備のツールチップの枠)"),
    ("Architectury API", "architectury-api", 419699, 8492726, "13.0.11", "必須(Simply Tooltips の前提)"),
    ("Fzzy Config", "fzzy-config", 1005914, 8883390, "0.7.7", "必須(Simply Tooltips の前提)"),
    ("Kotlin for Forge", "kotlin-for-forge", 351264, 8335665, "5.12.0", "必須(Fzzy Config の前提)"),
    # 推奨
    ("Tide 2", "tide", 884685, 8570111, "2.1.1", "推奨(釣り)"),
    ("Cloth Config API", "cloth-config", 348521, 5729127, "15.0.140", "推奨(Tide の前提)"),
    ("Hands-On Fishing", "hands-on-fishing", 1845118, 10237359, "1.1.4", "推奨(釣り)"),
    ("Diegesis", "diegesis", 1790227, 10237194, "1.0.0-beta.25", "推奨(Hands-On Fishing の前提・3D の台)"),
    ("Sodium", "sodium", 394468, 6382651, "0.6.13", "推奨(描画)"),
    ("Iris Shaders", "irisshaders", 455508, 6661598, "1.8.12", "推奨(シェーダー)"),
    ("ImmediatelyFast", "immediatelyfast", 686911, 9165518, "1.6.15", "推奨(描画)"),
    ("Entity Culling", "entityculling", 448233, 9100286, "1.11.3", "推奨(描画。開発は 1.12.3。CurseForge で 1.12.3 の 1.21.1 NeoForge 版の番号が見つからず 1.11.3)"),
    # 軽量化(依頼者 2026-12-17)
    ("Lithium", "lithium", 360438, 8330365, "0.15.4", "軽量化"),
    ("FerriteCore", "ferritecore", 429235, 7524151, "7.0.3", "軽量化"),
    ("ModernFix", "modernfix", 790626, 9101836, "5.27.26", "軽量化"),
    # リソースパック
    ("Excalibur", "excalibur", 326818, 5710779, "V1.21.1", "推奨(リソースパック。All Rights Reserved。説明ページに元のページへのリンクを書く)"),
]
EXCALIBUR_FILE = "Excalibur_V1.21.1.zip"
# MMMO を CurseForge に載せたら (projectID, fileID) を書く
MMMO_PROJECT = (1881924, 10418761)  # CurseForge の MMMO 0.1.3(2026-12-19。0.1.2 は 10405819、0.1.1 は 10405291、0.1.0 は 10383237)
# MMMO Shader を CurseForge に載せた番号 (projectID, fileID, ファイル名)。CurseForge のパックは CurseForge に無い物を入れられないので overrides でなくこちら
MMMO_SHADER = (1882129, 10385216, "MMMO-Shader.zip")  # 2026-12-18 に上げた
# MMMO Lite(perf ブランチの perf/)を CurseForge に載せた番号 (projectID, fileID)。依頼者 2026-12-18「パックに入れる」
MMMO_LITE = (1882178, 10385744)  # 0.1.0(origin/perf 11ef2bbc から build)


def main():
    args = sys.argv[1:]
    shader = Path(args[args.index("--shader") + 1]) if "--shader" in args else None
    with_jar = "--with-mmmo-jar" in args
    # --no-shader: MMMO Shader を入れない(2026-12-18 依頼者「一旦抜いて」。シェーダーの計画が未承認の間)
    shader_cf = None if "--no-shader" in args else MMMO_SHADER
    # パックの版(既定は MMMO の mod_version)。--pack-version 0.1.1 で上書き
    version = args[args.index("--pack-version") + 1] if "--pack-version" in args else next((l.split("=", 1)[1].strip() for l in (ROOT / "gradle.properties").read_text(encoding="utf-8").splitlines() if l.startswith("mod_version=")), "0")
    out_dir = ROOT / "build/modpack"
    work = out_dir / "work"
    if work.exists():
        shutil.rmtree(work)
    ov = work / "overrides"
    (ov / "config").mkdir(parents=True)

    files = [{"projectID": p, "fileID": f, "required": True} for _, _, p, f, _, _ in FILES]
    if MMMO_PROJECT:
        files.append({"projectID": MMMO_PROJECT[0], "fileID": MMMO_PROJECT[1], "required": True})
    if MMMO_LITE:
        files.append({"projectID": MMMO_LITE[0], "fileID": MMMO_LITE[1], "required": True})
    if shader_cf:
        files.append({"projectID": shader_cf[0], "fileID": shader_cf[1], "required": True})
    if not MMMO_PROJECT and with_jar:
        (ov / "mods").mkdir()
        mod_version = next(l.split("=", 1)[1].strip() for l in (ROOT / "gradle.properties").read_text(encoding="utf-8").splitlines() if l.startswith("mod_version="))
        shutil.copy2(ROOT / ("build/libs/mmmo-%s.jar" % mod_version), ov / "mods" / ("mmmo-" + version + ".jar"))
    manifest = {
        "minecraft": {"version": MC, "modLoaders": [{"id": NEOFORGE, "primary": True}]},
        "manifestType": "minecraftModpack",
        "manifestVersion": 1,
        "name": PACK_NAME,
        "version": version,
        "author": AUTHOR,
        "files": files,
        "overrides": "overrides",
    }
    (work / "manifest.json").write_text(json.dumps(manifest, indent=2, ensure_ascii=False), encoding="utf-8")
    rows = "".join('<li><a href="https://www.curseforge.com/minecraft/%s/%s">%s</a> (%s)</li>\n'
                   % ("texture-packs" if s == "excalibur" else "mc-mods", s, n, v) for n, s, _, _, v, _ in FILES)
    (work / "modlist.html").write_text("<ul>\n" + rows + "</ul>\n", encoding="utf-8")

    # シェーダーは入れて最初は無効(依頼者 2026-12-17)
    if shader_cf:
        (ov / "config/iris.properties").write_text("shaderPack=%s\nenableShaders=false\n" % shader_cf[2], encoding="utf-8")
    elif shader:
        (ov / "shaderpacks").mkdir()
        shutil.copy2(shader, ov / "shaderpacks" / shader.name)
        (ov / "config/iris.properties").write_text("shaderPack=%s\nenableShaders=false\n" % shader.name, encoding="utf-8")
    # リソースパックは最初から有効、チュートリアルは出さない(options.txt はこの 2 行だけ。ほかの設定は Minecraft の既定)
    (ov / "options.txt").write_text('resourcePacks:["vanilla","file/%s"]\ntutorialStep:none\n' % EXCALIBUR_FILE, encoding="utf-8")

    out_dir.mkdir(parents=True, exist_ok=True)
    out = out_dir / ("%s-%s%s.zip" % (PACK_NAME, version, "-test" if with_jar and not MMMO_PROJECT else ""))
    with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
        for f in sorted(work.rglob("*")):
            if f.is_file():
                z.write(f, f.relative_to(work).as_posix())
    print(out)


if __name__ == "__main__":
    main()
