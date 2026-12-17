"""専用スキルの持ち主(skill/SkillOwners。依頼者の決定 2026-11-16)を、クラスと上級職の JSON から書く。python3 tools/gen_skill_owners.py

書く物:
  assets/mmmo/skill_owners.json   スキル → ["class:<クラス>" か "job:<上級職>", ...](画面の説明で使う。判定はサーバーの SkillOwners)
  assets/mmmo/lang/ja_jp.json     専用の行の文
クラスか上級職のスキルを変えたら走らせる。
"""
import glob
import json
import os

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
RPG = os.path.join(ROOT, 'src/main/resources/data/mmmo/rpg')
ASSETS = os.path.join(ROOT, 'src/main/resources/assets/mmmo')
LANG = os.path.join(ASSETS, 'lang/ja_jp.json')


def main():
    owners = {}
    for kind, folder in (('class', 'classes'), ('job', 'jobs')):
        for f in sorted(glob.glob(os.path.join(RPG, folder, '*.json'))):
            name = os.path.basename(f)[:-5]
            d = json.load(open(f, encoding='utf-8'))
            for s in d.get('skills', []) + d.get('exclusive', []) + ([d['ultimate']] if d.get('ultimate') else []):
                owners.setdefault(s, []).append('%s:%s' % (kind, name))   # 奥義は上級職どうしで同じ物がある
    with open(os.path.join(ASSETS, 'skill_owners.json'), 'w', encoding='utf-8') as f:
        json.dump(dict(sorted(owners.items())), f, ensure_ascii=False, indent=2)
        f.write('\n')
    with open(LANG, encoding='utf-8') as f:
        lang = json.load(f)
    lang.update({
        'mmmo.skill.owner': '専用: %s',
        'mmmo.skill.owner_half': '専用: %s(あなたが使うと威力と効果が半分)',
        'mmmo.skill.common': '共通スキル',
    })
    with open(LANG, 'w', encoding='utf-8') as f:
        json.dump(lang, f, ensure_ascii=False, indent=2)
        f.write('\n')
    print('owners', len(owners))


if __name__ == '__main__':
    main()
