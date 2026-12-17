"""修練の装身具(経験値が上がる専用装備。依頼者の指示 2026-12-01。loot/TrainingGear)の絵・模型・レシピ・Curios の札を書く。
絵は装飾品の元の絵(tools/item_src/acc。基本の装飾品と同じ形)を、翡翠と白銀の色へ塗り直す(修練 = 若葉の色)。
使い方: python3 tools/gen_training_gear.py
"""
import json
import os

from PIL import Image
import stable_png  # noqa: E402,F401  画素が同じ PNG は書き直さない(2026-12-09: 生成元のずれ)

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
ASSETS = os.path.join(ROOT, 'src/main/resources/assets/mmmo')
DATA = os.path.join(ROOT, 'src/main/resources/data')
KINDS = {'ring': 2, 'necklace': 3, 'bracelet': 2}   # 種類 → 主の素材(宝石)の数(宝飾の装飾品のレシピと同じ)


# 絵は装飾品の元の絵(依頼者の絵 tools/item_src/acc。基本の指輪・首飾り・腕輪と同じ形)を、翡翠と白銀へ塗り直す(gen_acc_looks と同じやり方)。
# 依頼者の指示 2026-12-09「巻物とか修練の装身具とかのテクスチャが適応されてないやつも適応して」: 前は古い絵(textures/item/ring.png など)の塗り直しで、ほかの装飾品と絵の作りが違っていた
JADE = (52, 178, 128)
SILVER = (198, 204, 216)


def draw(kind):
    import gen_acc_looks as AL
    AL.G.MATS['_training_jade'] = (JADE, 'gem')
    AL.G.MATS['_training_silver'] = (SILVER, 'metal')
    file, classify = AL.SHAPES[kind][AL.BASE_SHAPE[kind]]
    mats = {'metal': '_training_silver', 'clasp': '_training_silver', 'cord': '_training_silver', 'gem': '_training_jade'}
    if classify is AL.R.one:      # 部位が 1 つの形(腕輪の鎖の輪)は、全体を翡翠に
        mats = {'metal': '_training_jade'}
    return AL.recolor(file, classify, mats)


def main():
    for kind, count in KINDS.items():
        name = 'training_' + kind
        # 絵はほかの装飾品と同じ textures/item/acc の下(item_paint が塗り直すのは textures/item の直下の 16×16 だけ)
        draw(kind).save(os.path.join(ASSETS, 'textures/item/acc', name + '.png'))
        old = os.path.join(ASSETS, 'textures/item', name + '.png')
        if os.path.exists(old):
            os.remove(old)
        with open(os.path.join(ASSETS, 'models/item', name + '.json'), 'w') as f:
            json.dump({'parent': 'minecraft:item/generated', 'textures': {'layer0': 'mmmo:item/acc/' + name}}, f, indent=2)
            f.write('\n')
        with open(os.path.join(DATA, 'mmmo/rpg/recipes', 'jewel_' + name + '.json'), 'w') as f:
            json.dump({'line': 'jewel', 'result': 'mmmo:' + name, 'kind': 'gear', 'group': 'gem', 'count': count, 'exp': 12}, f, indent=2)
            f.write('\n')
        tag = os.path.join(DATA, 'curios/tags/item', kind + '.json')
        t = json.load(open(tag))
        if 'mmmo:' + name not in t['values']:
            t['values'].append('mmmo:' + name)
        with open(tag, 'w') as f:
            json.dump(t, f, indent=2)
            f.write('\n')
    print('training gear', list(KINDS))


if __name__ == '__main__':
    main()
