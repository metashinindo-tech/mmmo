"""人が描いた素材の割り当て(93 個)。元絵 = malcolmriley/unused-textures(CC BY 4.0)の items/ のファイル名。書き出しは gen_human_items.py。"""
# 名前: (素材, 色相, 彩度, 明るさ[, 'warm' = 赤〜黄の画素だけ塗り替え])
A='alchemy_';R='artifact_';M='material_';D='mobdrop_'
DROP={
'ape_ice':(M+'crystal_blue',),'ash_bone':(D+'gristle',.08,.45,.72),'banshee_veil':(M+'fabric',.55,1.5,.95),'boat_splinter':(M+'rock_petrifiedwood',),
'chief_shard':(M+'crystal_phosphophyllite_2',),'chimera_mane':(M+'fleece_orange_2',),'coffin_plank':('part_plate_large_wood',None,.7,.7),'cursed_straw':(M+'fiber_straw',.12,.7,.8),
'deer_antler':(M+'coral_ashen',.09,2.6,1.25),'drowned_weed':(M+'fiber_green',.36,.9,.95),'dryad_bark':(M+'fiber_bagasse',.07,1.15,.75),'fist_core':(R+'lodestone',),
'frost_crystal':('gem_sapphire_raw',),'frost_petal':('plant_petals_lotus',.55),'gale_core':('magic_essence_soul_gem_large',),'gargoyle_obsidian':(M+'rock_obsidianshards',),
'giant_beard':(M+'fleece_white_3',.55,2.5,1),'glass_fin':('gem_nacre_2',.11,1.6,1),'golem_glass':(M+'crystal_golden',),'heartwood':(R+'woodheart',),'ifrit_ember':(R+'malignember',),
'lamia_scale':(D+'guardian_scales',.24,1.2,1),'leopard_pelt':(D+'hide_ocelot',None,.2,.92),'mandrake_root':('plant_root_monkshood',),'manticore_stinger':(D+'venomsac',),
'mirage_fur':(M+'fleece_cream_2',),'moss_pelt':(M+'fleece_green_2',),'mourning_jet':(M+'blob_rubber_vulcanized',.7,1.6,1.15),'peat_lump':(M+'rock_peat',),'queen_silk':('part_thread_silk',),
'puppet_string':('part_thread_red',),'rime_core':(M+'blob_icy',),'rock_core':(R+'oddstone',),'salt_crystal':(M+'crystal_salt',),'spider_silk':(M+'fiber_silk',),'spirit_seed':('seeds_acorn',.42,1,1.1),
'spore_sac':(D+'creepergall',),'troll_hide':(D+'hide_scraped_clean',.24,.95,.72),'vessel_shard':(M+'clay_tablet_fancy_large',),'violin_string':(M+'fiber_synthetic',),'wisp_ember':('magic_essence_soul_dust',),
'wyvern_scale':(D+'guardian_scales',),'marsh_herb':('plant_flax_flower_purple',),'frost_ore':('chunk_raw_ore_4',),'bog_iron_ore':('chunk_raw_ore_3',)}
USE={
'fortune_tonic':(A+'bottle_green_potion',),'wisdom_tonic':(A+'bottle_indigo_potion',),'fest_tonic':(A+'bottle_goldenrod_potion',),
'ward_bleed':(A+'potion_4',),'ward_poison':(A+'potion_4',.27,.95,.95,'warm'),'ward_stun':(A+'potion_4',.13,1,1.35,'warm'),
'enhance_stone':(R+'tablet_slate_sga_h',.53),'wish_shard':('gem_topaz_medium',),'travel_scroll':('book_scroll_rune_0',),'class_scroll':('book_scroll_rune_2',),
'skill_book':('book_grimoire_celestial',),'look_book':('book_grimoire_abyssal',.36,.75,.95,'book'),'guide_book':('book_grimoire_wild',.6,.8,1.05,'book'),
'pouch':('tool_pouch_brown',),'pouch_small':('tool_pouch_small',),'fishing_crate':('crate_plain',),'card_pack':('book_paper_dossier_5',),'unit_seal':('part_paper_contract_sealed',),
'lord_bait_calm':('blob_alchemy_wax_red',),'lord_bait_elda':('blob_alchemy_wax_green',),'lord_bait_glacie':('blob_alchemy_wax_blue',),'lord_bait_nocte':('blob_alchemy_wax_brown',),'lord_bait_riefe':('blob_alchemy_wax_gold',),
'seed_meadow_herbs':('seeds_generic_grain',),'seed_forest_herbs':('seeds_generic_sprouting',),'seed_desert_herbs':('seeds_pepper',),'seed_snow_herbs':('seeds_honeydew',),'seed_marsh_herbs':('seeds_pigtails',),
'old_coin':('metal_coin_fancy_silver_3',),'buyer_coin':('metal_coin_fancy_gold_4',),'ferry_coin':('metal_coin_fancy_copper',),'coin_bone':('metal_coin_fancy_silver_2',),'coin_mold':(R+'clay_tablet_medium',),'warlord_badge':('metal_coin_steel',),
'soul_stone_mask_owl':(R+'soulstone.large',.76),'soul_stone_star_ram':(R+'soulstone.large',.15,.9,1.1),'soul_stone_vessel_colossus':(R+'soulstone.large',.08,.9,1),'soul_stone_frost_wyvern':(R+'soulstone.large',.54),'soul_stone_grudge_whale':(R+'soulstone.large',.63,1.1,.9),'soul_stone_crater_dragon':(R+'soulstone.large',.0,1.1,1),
'djinn_orb':(R+'bound_crystal_5',.6,1.1,1,'pink'),'lich_phylactery':(R+'amulet',),'horn_reed':(R+'flute',),'lantern_glass':('gem_prism_tall',.12,3,1.05),'harp_chime':('gem_topaz_cabochon',),'ember_page':('paper_note_brochure',),'wyvern_stamina_feed':('food_slab_beef_raw',),'toad_eye':(M+'blob_rubber_natural','eye')}
