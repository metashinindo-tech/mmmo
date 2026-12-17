"""公開用のソースを、履歴なしで書き出す(開発用の道具。jar に入れない)。

依頼者の決定 2026-12-17: プログラムを GPL-3.0 にしたので、jar を配る時はソースも公開する。
今の repo(非公開)の履歴には作者のメールアドレスがあるので、履歴なしの新しい公開 repo に入れる(案 1)。

使い方: python tools/export_public.py <出力フォルダ>
  git が管理しているファイルから、下の EXCLUDE を除いて写す。出力フォルダは空にしてから写す。
除く物:
  - tools/shaderpack/patch_ray.py: Ray のコードの一部を目印に含む(Ray のライセンスは別の作品にコードの一部を入れて配ることを禁じる)
  - CLAUDE.md・KNOWHOW.md・docs/notes/: 作業の決まりと作業の記録(作るのに要らない)
  - shaderpacks/: 自作のシェーダー(MOD を作るのに要らない。配るなら別に)
"""
import shutil
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
EXCLUDE_FILES = {"tools/shaderpack/patch_ray.py", "CLAUDE.md", "KNOWHOW.md"}
EXCLUDE_DIRS = ("docs/notes/", "shaderpacks/")


def main():
    out = Path(sys.argv[1])
    if out.exists():
        shutil.rmtree(out)
    files = subprocess.run(["git", "-C", str(ROOT), "ls-files", "-z"], capture_output=True, check=True).stdout.decode("utf-8").split("\0")
    n = 0
    for rel in files:
        if not rel or rel in EXCLUDE_FILES or rel.startswith(EXCLUDE_DIRS):
            continue
        src = ROOT / rel
        if not src.is_file():
            continue
        dst = out / rel
        dst.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(src, dst)
        n += 1
    print(n, "files ->", out)


if __name__ == "__main__":
    main()
