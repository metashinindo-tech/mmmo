"""落とし物の表の追加効果をまとめる(依頼者の決定 2026-11-15)。gen_drops_*.py が書き出す前に通す。
スキルのマナ 1〜4 → spell_cost_1(枠を区別しない)、反射 → 反撃(近接も弾も)。まとめて同じ種類が 2 つになる時は、近い働きの種類で埋める(行の数は変えない)。
"""
MERGE = {'reflection': 'thorns', 'spell_cost_2': 'spell_cost_1', 'spell_cost_3': 'spell_cost_1', 'spell_cost_4': 'spell_cost_1'}
FILL = {'thorns': ['def', 'max_hp', 'hp_regen', 'agi'], 'spell_cost_1': ['max_mana', 'mana_regen', 'int', 'spell_pct']}


def merge(entries):
    for e in entries:
        src = e.get('affixes', [])
        neg = set(e.get('negative', []))
        out, out_neg = [], []
        for a in src:
            b = MERGE.get(a, a)
            if b in out:
                b = next(f for f in FILL[b] if f not in out and f not in src)
            out.append(b)
            if a in neg:
                out_neg.append(b)
        if 'affixes' in e:
            e['affixes'] = out
        if 'negative' in e:
            e['negative'] = out_neg
    return entries
