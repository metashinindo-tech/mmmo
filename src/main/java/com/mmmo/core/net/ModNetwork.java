package com.mmmo.core.net;

import com.mmmo.Mmmo;
import com.mmmo.client.ClientHooks;
import com.mmmo.combat.hit.DamageNumberPayload;
import com.mmmo.combat.hit.HitFxPayload;
import com.mmmo.npc.DialogueChoicePayload;
import com.mmmo.npc.DialoguePayload;
import com.mmmo.npc.DialogueRunner;
import com.mmmo.playerclass.AllocateStatPayload;
import com.mmmo.playerclass.PlayerRpgPayload;
import com.mmmo.playerclass.Progression;
import com.mmmo.playerclass.Stat;
import com.mmmo.quest.QuestSyncPayload;
import com.mmmo.skill.SkillRunner;
import com.mmmo.skill.SkillStatePayload;
import com.mmmo.skill.UseSkillPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** 通信の登録。クライアント行きの処理は ClientHooks を1枚挟む(サーバーで描画のクラスを読み込まないため)。 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class ModNetwork {

    /** 通信の版。中身の形を変えたら上げる。 */
    public static final String VERSION = "154";   // 154: 遺跡で選ぶ画面と呪い(ruins_pick・ruins_picked・ruins_state。2026-12-24)。153: 変遷する遺跡の札(ruins_state。2026-12-24)。151: 燃える前の都の札(memory_state。2026-12-24)。150: 依頼の場面の印と棒(scene_view。2026-12-24)。149: やられた時の画面(death_info)と箱の「まとめて入れる」(box_stack。2026-12-24)。148: 持ち物の画面の装飾品の枠(accessory_click。2026-12-24)。147: 受けている依頼の報酬(quest_sync の reward。2026-12-24)。146: 製作のミニゲームの始まりに難しさ(forge_start の diff。2026-12-18)。145: 竜翼の叩きつけの合図(dragoon_slam。2026-12-17)。144: 鍛冶のミニゲーム(forge_start・forge_action・forge_result。2026-12-11)。143: 傀儡の同期の値に持ち主(傀儡子の画面に傀儡の体力。2026-12-10)。142: 予兆の印の動く印(telegraph の elapsed。赤い粒の輪を赤いエリアに統一。2026-12-10)。141: 傭兵の役割(fort_state の kit を外し hires に役割。siege_action の BUY・FIRE を外した。Siegeworks を外した。2026-12-09)。140: 攻城戦の傭兵(fort_state の hires、siege_action の HIRE、データ部品 mmmo:unit。2026-12-09)。139: スキルボードの合図に獣の血の獣(board_action の長さ 40。2026-12-08)。138: ボスの戦いの案内(boss_guide)・灰に沈む王の同期の値に場の外(OUTSIDE。2026-12-08)。137: 馬具の着せ替えを無くした(MountTackPayload・MountRecord の tack。2026-12-08)。136: 防壁系のスキルの膜(ward。2026-12-08)。135: スキルボードのマスに払う魂石(BoardStatePayload の stone・lordStones。2026-12-07)。134: スキルボード(BoardStatePayload・BoardActionPayload。2026-12-06)。133: 灰の湖を渡る舟の舵と灯(FerryInputPayload)・舟の演出の種類(MobFx に 4 つ。2026-11-30)。132: 灰に沈む王を倒した後の終わりの演出の合図(AshEndingPayload。2026-11-30)。131: 敵の技のエフェクトに王の最期(mob_fx の KING_REQUIEM。2026-11-30)。130: 敵の同期の値に構えの速さ(ACTION_PACE。ボスの型の windup。2026-11-30)。129: 敵の技のエフェクトに灰に沈む王の大技(mob_fx の KING_BEAM・KING_CROWN・KING_DOOM・KING_DOOM_BLAST・WISH_LANTERN・FLOOR_CRACK・FLOOR_FALL。2026-11-30)。128: 敵の同期の値に溜めの変化(ACTION_HOLD。2026-11-30)。127: 敵の技のエフェクトに鐘の響きと魂の火柱(mob_fx の BELL_TOLL・SOUL_PILLAR。2026-11-29)。126: 敵の技のエフェクトに流砂と光線(mob_fx の SAND_VORTEX・LIGHT_RAY。2026-11-29)。125: 敵の技のエフェクトにエルダのボスの大技の種類(mob_fx の MOONLIGHT・ROOT_LINE・PETAL_RAIN・MAGIC_CIRCLE・GHOST_CLEAVE・SWORD_RAIN・GROUND_RUPTURE。2026-11-29)。124: 敵の技のエフェクトにボスの大技の種類(mob_fx の WIND_STORM・WIND_BLADE・ROCKFALL・RADIANT_BURST・CRYSTAL_ERUPT・BOSS_DASH。2026-11-29)。123: 敵の技のエフェクトにボスの飾りの種類(mob_fx の BOSS_*。2026-11-29)。122: キャラを選ぶ画面(character_state・character_select)。121: ジェムを無くした(店の状態からジェムの枠とまとめる費用を外した。2026-11-28)。120: 宝箱とミミックの机(mimic_state)。119: 巨き拳の攻撃の合図に連打(fist_attack の rapid)。118: slot_state に演出の脚本(show)。117: quest_sync の依頼に報告する NPC の場所(reportX・reportZ)。116: 取引の状態に確定が外れた訳(trade_state の problem)。115: パチンコをピンボールに(pachinko の形を変えた・pinball_input)。114: 巨き拳の攻撃の合図に狙う向き(fist_attack の yaw)。113: データコンポーネント mmmo:skin と見た目の書(カジノ)。112: 敵の技のエフェクトに飛ぶ目と眠りの種類(mob_fx)。111: 巨き拳の攻撃(fist_attack)。110: スキルのエフェクトに組み合わせの弾け(skill_fx の種類 MIX)。109: 記録と目録の画面に分類のタブ(record)・施設の入口の浮き文字(facility_fronts)。108: skill_state に溜めのあるスキルの溜まった数(charges)。107: プレイヤーの強化の演出(buff_fx)。106: 敵の技のエフェクトに金と封印の種類(mob_fx)。105: 引き寄せる場(pull)・敵の技のエフェクトに澱の種類(mob_fx)・壊せる物に綱(ice_prop の同期データ)。104: 敵の技のエフェクトに炎と溶岩の種類(mob_fx)。103: 敵の技のエフェクトに氷の種類(mob_fx の種類が増えた)・壊せる氷の物(ice_prop)。102: 砦の防衛戦(siege_action の DEFEND、fort_state の DEFENSE)。101: 投刃士の刺さった刃(stuck_blade)。100: 称号(title_state・title_select・title_show)。99: パーティ募集の掲示板(recruit_action・recruit_state)。98: 持ち物の並べ替え(inventory_sort)。97: 転職の巻物で選んだクラス(class_scroll)。96: party_vitals にマナと害のある効果の色・砦の破壊モード(fort_build)。95: レイドのボスの登場演出(raid_intro)。94: 変身の獣の技の動き(morph_anim)。93: スキルの演出の爆発・メテオ・炎の道と使った人(skill_fx)。92: 砦と攻城戦(fort_state・siege_action)。91: clan_state に副リーダー・紋章・クランの経験値・週の依頼、clan_action に OFFICER・EMBLEM。90: 生産盤を 3×3 の 9 マスに(craft_action の盤)。89: guild_state に地域のサブの依頼(subs)。88: passives に通常の枠の数(normalSlots)。87: 作った装備の銘(データ部品 maker)。86: 自分の落とし物を光らせる(own_drop)。85: 生産の素材の説明(material_info。製作台の外でも)。84: 目録を開く合図(catalog_request)。83: skill_loadout の fixed は固有スキル(付け外しできる)、equipped は 4 つの枠すべて。82: 召喚士の号令(summon_order)。81: デザリアの武器の印(ArmsTag)に見た目の番号 look(人ごとに被らない)。80: パチンコ(pachinko)。79: 魔物レース・魔物の闘技(pool_state)。78: カジノの机(roulette_state・card_table_state)。77: スロットをその場で遊ぶ(slot_state。casino_state から出目を外す)。76: カジノ(casino_state・casino_action)。 75: 会話の依頼の報酬(dialogue の reward)と勧められた依頼の報酬(quest_sync の offers の exp・vel)。 74: データ部品 raid_power を消した(固有武器の固有能力をやめた)。73: レイドの報酬の固有効果(データ部品 raid_power)。72: skill_show(スキルごとの自作の演出)。71: skill_state にデザリアの決まり破りのゲージ。70: デザリアが宿る印(ArmsTag に抜ける時刻)と合図 SEAT。69: 敵の同期データに今の技・反応の動きと始めた時刻(部位の当たり判定の位置を両側で揃える)。68: rift_strike に pitch・reach(裂け目刺しを 1 体へ・刃が見える形に)。67: rift_strike(暗殺者の裂け目刺しの裂け目)。66: arms_rift(デザリア武具型の顕現の裂け目の演出)。65: identify_reveal(鑑定でレア以上が出た時の演出)。64: guild_track(受けているギルドの依頼を追跡に出す)。63: quest_sync の offers の locked と done。62: スキルのエフェクトに多重障壁と歌(skill_fx の種類が増えた)。61: 勧められた依頼とやめる(quest_sync の offers、quest_action)。60: 弓の溜め射ち(bow_draw)。59: 弾の矢の印(magic_bolt の arrow)。58: スキルのエフェクト(skill_fx)。57: 装備の組み替え台(loadout_state・loadout_action)。56: パッシブ(passives・passive_action)、craft_state の速さの文字。55: craft_state の材料に使える物と要求(crafts・req)。54: 属性のジェム(shop_state に gems・combineFees、shop_action に GEM_*。データ部品 gems)。53: 生産の素材 2 種類と武器の速さ(craft_action の枠 0 が「1 つ目|2 つ目|速さ」、craft_state のレシピに group2)。52: craft_state の材料の affix が「種類:下:上」(値の幅)。51: 生産の材料にレベルと★(craft_state の補助・触媒の min = レベル、tier = ★)。50: 生産の材料の行を複数(craft_state の affix が「種類:重み,…」)。49: 職の極め(mastery)。48: 交易場(market_action・market_state)。47: プレイヤーどうしの取引(trade_action・trade_state・取引の画面)。46: 銀行の画面(倉庫の頁・素材倉庫。bank_state・bank_action)。45: 生産盤を Wynncraft 式に(素材の★・材料 6 枠・作るレベル。データ部品 tier・wear_rate)。44: 依頼の同期に今の章(地図の霧)。43: レア度ミシックとミシックの固有の能力(データ部品 mythic_power)。42: gameplay-noct を合流(41: 魔物の図録。gameplay-calm)

    private ModNetwork() {}

    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar r = event.registrar(VERSION);
        // 竜翼の叩きつけ(skill/DragoonWing。2026-12-17)
        r.playToServer(com.mmmo.skill.DragoonSlamPayload.TYPE, com.mmmo.skill.DragoonSlamPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) com.mmmo.skill.DragoonWing.requestSlam(player);
        }));
        // 灰の湖を渡る舟の舵と灯(world/AshFerry。2026-11-30)
        r.playToServer(com.mmmo.world.FerryInputPayload.TYPE, com.mmmo.world.FerryInputPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) com.mmmo.world.AshFerry.input(player, payload.steer(), payload.lantern());
        }));
        // 称号(title/Titles。2026-11-25)
        r.playToServer(com.mmmo.title.TitleSelectPayload.TYPE, com.mmmo.title.TitleSelectPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) com.mmmo.title.Titles.select(player, payload.id());
        }));
        r.playToClient(com.mmmo.title.TitleStatePayload.TYPE, com.mmmo.title.TitleStatePayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.titleState(payload)));
        r.playToClient(com.mmmo.title.TitleShowPayload.TYPE, com.mmmo.title.TitleShowPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.titleShow(payload)));
        // パーティ募集の掲示板(party/Recruits。2026-11-24)
        r.playToServer(com.mmmo.party.RecruitActionPayload.TYPE, com.mmmo.party.RecruitActionPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) com.mmmo.party.Recruits.act(player, payload);
        }));
        r.playToClient(com.mmmo.party.RecruitStatePayload.TYPE, com.mmmo.party.RecruitStatePayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.recruitState(payload)));
        // 持ち物の並べ替え(loot/InventorySort。2026-11-24)
        r.playToServer(com.mmmo.loot.InventorySortPayload.TYPE, com.mmmo.loot.InventorySortPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) com.mmmo.loot.InventorySort.sort(player);
        }));
        // 箱の画面の「まとめて入れる」(loot/BoxStack)・死んだ時に失った物(playerclass/DeathInfoPayload。2026-12-24)
        r.playToServer(com.mmmo.loot.BoxStackPayload.TYPE, com.mmmo.loot.BoxStackPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) com.mmmo.loot.BoxStack.stack(player);
        }));
        r.playToClient(com.mmmo.world.MemoryStatePayload.TYPE, com.mmmo.world.MemoryStatePayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.memoryState(payload)));
        r.playToClient(com.mmmo.world.ruins.RuinsStatePayload.TYPE, com.mmmo.world.ruins.RuinsStatePayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.ruinsState(payload)));
        r.playToClient(com.mmmo.world.ruins.RuinsPickPayload.TYPE, com.mmmo.world.ruins.RuinsPickPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.ruinsPick(payload)));
        r.playToServer(com.mmmo.world.ruins.RuinsPickedPayload.TYPE, com.mmmo.world.ruins.RuinsPickedPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) com.mmmo.world.ruins.Ruins.picked(player, payload.index());
        }));
        r.playToClient(com.mmmo.quest.SceneViewPayload.TYPE, com.mmmo.quest.SceneViewPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.sceneView(payload)));
        r.playToClient(com.mmmo.playerclass.DeathInfoPayload.TYPE, com.mmmo.playerclass.DeathInfoPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.deathInfo(payload)));
        // 持ち物の画面の装飾品の枠(loot/AccessorySlots。2026-12-24)
        r.playToServer(com.mmmo.loot.AccessoryClickPayload.TYPE, com.mmmo.loot.AccessoryClickPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) com.mmmo.loot.AccessorySlots.click(player, payload);
        }));
        // キャラを選ぶ画面(playerclass/Characters。2026-11-29)
        r.playToServer(com.mmmo.playerclass.CharacterSelectPayload.TYPE, com.mmmo.playerclass.CharacterSelectPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) com.mmmo.playerclass.Characters.select(player, payload.slot());
        }));
        r.playToClient(com.mmmo.playerclass.CharacterStatePayload.TYPE, com.mmmo.playerclass.CharacterStatePayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.characterState(payload)));
        // 転職の巻物(playerclass/ClassScroll。2026-11-24)
        r.playToServer(com.mmmo.playerclass.ClassScrollPayload.TYPE, com.mmmo.playerclass.ClassScrollPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) com.mmmo.playerclass.ClassScroll.change(player, payload.classId());
        }));
        // 交易場(economy/market)
        r.playToServer(com.mmmo.economy.market.MarketActionPayload.TYPE, com.mmmo.economy.market.MarketActionPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) com.mmmo.economy.market.Market.act(player, payload);
        }));
        r.playToClient(com.mmmo.economy.market.MarketStatePayload.TYPE, com.mmmo.economy.market.MarketStatePayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.marketState(payload)));
        // プレイヤーどうしの取引(economy/trade)
        r.playToServer(com.mmmo.economy.trade.TradeActionPayload.TYPE, com.mmmo.economy.trade.TradeActionPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer player)) return;
            if (payload.kind() == com.mmmo.economy.trade.TradeActionPayload.MONEY) com.mmmo.economy.trade.Trade.setMoney(player, payload.amount());
            else if (payload.kind() == com.mmmo.economy.trade.TradeActionPayload.READY) com.mmmo.economy.trade.Trade.toggleReady(player);
        }));
        r.playToServer(com.mmmo.house.LoadoutActionPayload.TYPE, com.mmmo.house.LoadoutActionPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof net.minecraft.server.level.ServerPlayer player) com.mmmo.house.Loadouts.act(player, payload.pos(), payload.set());
        }));
        r.playToClient(com.mmmo.house.LoadoutStatePayload.TYPE, com.mmmo.house.LoadoutStatePayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.loadoutState(payload)));
        r.playToClient(com.mmmo.economy.trade.TradeStatePayload.TYPE, com.mmmo.economy.trade.TradeStatePayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.tradeState(payload)));
        r.playToServer(com.mmmo.mount.MountRenamePayload.TYPE, com.mmmo.mount.MountRenamePayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) com.mmmo.mount.Mounts.rename(player, payload.name());
        }));
        r.playToClient(HitFxPayload.TYPE, HitFxPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.hitFx(payload)));
        r.playToClient(DamageNumberPayload.TYPE, DamageNumberPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.damageNumber(payload)));
        r.playToClient(PlayerRpgPayload.TYPE, PlayerRpgPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.playerRpg(payload)));
        r.playToClient(SkillStatePayload.TYPE, SkillStatePayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.skillState(payload)));
        r.playToServer(com.mmmo.combat.weapon.BowDrawPayload.TYPE, com.mmmo.combat.weapon.BowDrawPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) {
                if (payload.down()) com.mmmo.combat.weapon.BowCharge.press(player);
                else com.mmmo.combat.weapon.BowCharge.release(player);
            }
        }));
        r.playToServer(com.mmmo.quest.QuestActionPayload.TYPE, com.mmmo.quest.QuestActionPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer player)) return;
            if (payload.action() == com.mmmo.quest.QuestActionPayload.ACCEPT) com.mmmo.quest.QuestRunner.acceptOffered(player, payload.id());
            else if (payload.action() == com.mmmo.quest.QuestActionPayload.ABANDON) com.mmmo.quest.QuestRunner.abandon(player, payload.id());
        }));
        r.playToServer(com.mmmo.world.SiegeActionPayload.TYPE, com.mmmo.world.SiegeActionPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) com.mmmo.world.Sieges.act(player, payload.kind(), payload.arg());
        }));
        r.playToServer(com.mmmo.world.CatalogRequestPayload.TYPE, com.mmmo.world.CatalogRequestPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) com.mmmo.world.Catalog.open(player);
        }));
        r.playToServer(com.mmmo.skill.summon.FistAttackPayload.TYPE, com.mmmo.skill.summon.FistAttackPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) com.mmmo.skill.summon.GiantFists.attack(player, payload.yaw(), payload.rapid());
        }));
        r.playToServer(com.mmmo.skill.summon.SummonOrderPayload.TYPE, com.mmmo.skill.summon.SummonOrderPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) com.mmmo.skill.summon.Summons.order(player);
        }));
        r.playToServer(UseSkillPayload.TYPE, UseSkillPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) SkillRunner.tell(player, SkillRunner.use(player, payload.slot()));
        }));
        r.playToClient(DialoguePayload.TYPE, DialoguePayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.dialogue(payload)));
        r.playToClient(QuestSyncPayload.TYPE, QuestSyncPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.quests(payload)));
        r.playToServer(DialogueChoicePayload.TYPE, DialogueChoicePayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) DialogueRunner.choose(player, payload.index());
        }));
        r.playToServer(AllocateStatPayload.TYPE, AllocateStatPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
            // スキルボードに置き換えた(2026-12-06): 点はボードのステータスのマスで振る
            if (ctx.player() instanceof ServerPlayer player) com.mmmo.skillboard.SkillBoard.sync(player);
        }));
        r.playToClient(com.mmmo.skillboard.BoardStatePayload.TYPE, com.mmmo.skillboard.BoardStatePayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.board(payload)));
        r.playToServer(com.mmmo.skillboard.BoardActionPayload.TYPE, com.mmmo.skillboard.BoardActionPayload.CODEC, com.mmmo.skillboard.BoardActionPayload::handle);
        r.playToClient(com.mmmo.world.ExplorePayload.TYPE, com.mmmo.world.ExplorePayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.explore(payload)));
        r.playToClient(com.mmmo.world.TravelStatePayload.TYPE, com.mmmo.world.TravelStatePayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.travel(payload)));
        r.playToServer(com.mmmo.world.TravelPayload.TYPE, com.mmmo.world.TravelPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) com.mmmo.world.Travel.travel(player, payload.target());
        }));
        r.playToClient(com.mmmo.craft.MaterialInfoPayload.TYPE, com.mmmo.craft.MaterialInfoPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.materialInfo(payload)));
        r.playToClient(com.mmmo.craft.CraftStatePayload.TYPE, com.mmmo.craft.CraftStatePayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.craftState(payload)));
        r.playToClient(com.mmmo.craft.CraftPreviewPayload.TYPE, com.mmmo.craft.CraftPreviewPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.craftPreview(payload)));
        r.playToServer(com.mmmo.craft.CraftActionPayload.TYPE, com.mmmo.craft.CraftActionPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) com.mmmo.craft.Crafting.act(player, payload.kind(), payload.recipe(), payload.board(), payload.level());
        }));
        r.playToClient(com.mmmo.craft.forge.ForgeStartPayload.TYPE, com.mmmo.craft.forge.ForgeStartPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.forgeStart(payload)));
        r.playToClient(com.mmmo.craft.forge.ForgeResultPayload.TYPE, com.mmmo.craft.forge.ForgeResultPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.forgeResult(payload)));
        r.playToServer(com.mmmo.craft.forge.ForgeActionPayload.TYPE, com.mmmo.craft.forge.ForgeActionPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) com.mmmo.craft.forge.Forging.act(player, payload);
        }));
        r.playToClient(com.mmmo.economy.WalletPayload.TYPE, com.mmmo.economy.WalletPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.wallet(payload)));
        r.playToClient(com.mmmo.world.BestiaryPayload.TYPE, com.mmmo.world.BestiaryPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.bestiary(payload)));
        r.playToClient(com.mmmo.loot.OwnDropPayload.TYPE, com.mmmo.loot.OwnDropPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.ownDrop(payload)));
        r.playToClient(com.mmmo.economy.IdentifyRevealPayload.TYPE, com.mmmo.economy.IdentifyRevealPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.identifyReveal(payload)));
        r.playToClient(com.mmmo.economy.ShopStatePayload.TYPE, com.mmmo.economy.ShopStatePayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.shop(payload)));
        r.playToServer(com.mmmo.economy.ShopActionPayload.TYPE, com.mmmo.economy.ShopActionPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) com.mmmo.economy.Shops.act(player, payload.kind(), payload.index());
        }));
        r.playToClient(com.mmmo.playerclass.MasteryPayload.TYPE, com.mmmo.playerclass.MasteryPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.mastery(payload)));
        r.playToClient(com.mmmo.economy.BankStatePayload.TYPE, com.mmmo.economy.BankStatePayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.bank(payload)));
        r.playToServer(com.mmmo.economy.BankActionPayload.TYPE, com.mmmo.economy.BankActionPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) com.mmmo.economy.Bank.act(player, payload);
        }));
        r.playToClient(com.mmmo.tavern.CardHandPayload.TYPE, com.mmmo.tavern.CardHandPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.cardHand(payload)));
        r.playToClient(com.mmmo.passive.PassivePayload.TYPE, com.mmmo.passive.PassivePayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.passives(payload)));
        r.playToServer(com.mmmo.passive.PassiveActionPayload.TYPE, com.mmmo.passive.PassiveActionPayload.CODEC, com.mmmo.passive.PassiveActionPayload::handle);
        r.playToClient(com.mmmo.quirk.QuirkPayload.TYPE, com.mmmo.quirk.QuirkPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.quirks(payload)));
        r.playToClient(com.mmmo.casino.CasinoStatePayload.TYPE, com.mmmo.casino.CasinoStatePayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.casino(payload)));
        r.playToClient(com.mmmo.casino.SlotStatePayload.TYPE, com.mmmo.casino.SlotStatePayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.slot(payload)));
        r.playToClient(com.mmmo.casino.table.MimicStatePayload.TYPE, com.mmmo.casino.table.MimicStatePayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.mimic(payload)));
        r.playToClient(com.mmmo.casino.table.RouletteStatePayload.TYPE, com.mmmo.casino.table.RouletteStatePayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.roulette(payload)));
        r.playToClient(com.mmmo.casino.pachinko.PachinkoPayload.TYPE, com.mmmo.casino.pachinko.PachinkoPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.pachinko(payload)));
        r.playToServer(com.mmmo.casino.pachinko.PinballInputPayload.TYPE, com.mmmo.casino.pachinko.PinballInputPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof net.minecraft.server.level.ServerPlayer sp) com.mmmo.casino.pachinko.Pachinko.input(sp, payload.pos(), payload.changes(), payload.ack());
        }));
        r.playToClient(com.mmmo.casino.table.PoolStatePayload.TYPE, com.mmmo.casino.table.PoolStatePayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.pool(payload)));
        r.playToClient(com.mmmo.casino.table.CardTableStatePayload.TYPE, com.mmmo.casino.table.CardTableStatePayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.cardTable(payload)));
        r.playToServer(com.mmmo.casino.CasinoActionPayload.TYPE, com.mmmo.casino.CasinoActionPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) com.mmmo.casino.Casino.act(player, payload.kind(), payload.value());
        }));
        r.playToClient(com.mmmo.guild.GuildStatePayload.TYPE, com.mmmo.guild.GuildStatePayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.guild(payload)));
        r.playToClient(com.mmmo.guild.GuildTrackPayload.TYPE, com.mmmo.guild.GuildTrackPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.guildTrack(payload)));
        r.playToServer(com.mmmo.guild.GuildActionPayload.TYPE, com.mmmo.guild.GuildActionPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) com.mmmo.guild.Guild.act(player, payload.kind(), payload.index());
        }));
        r.playToClient(com.mmmo.party.PartyStatePayload.TYPE, com.mmmo.party.PartyStatePayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.partyState(payload)));
        r.playToClient(com.mmmo.party.PartyVitalsPayload.TYPE, com.mmmo.party.PartyVitalsPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.partyVitals(payload)));
        r.playToServer(com.mmmo.party.PartyActionPayload.TYPE, com.mmmo.party.PartyActionPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) com.mmmo.party.Parties.act(player, payload.kind(), payload.target());
        }));
        r.playToClient(com.mmmo.world.FortStatePayload.TYPE, com.mmmo.world.FortStatePayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.forts(payload)));
        r.playToClient(com.mmmo.world.RecordPayload.TYPE, com.mmmo.world.RecordPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.record(payload)));
        r.playToClient(com.mmmo.world.MapInfoPayload.TYPE, com.mmmo.world.MapInfoPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.mapInfo(payload)));
        r.playToClient(com.mmmo.desaria.DesariaPayload.TYPE, com.mmmo.desaria.DesariaPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.desaria(payload)));
        r.playToClient(com.mmmo.skill.fx.RiftStrikePayload.TYPE, com.mmmo.skill.fx.RiftStrikePayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.riftStrike(payload)));
        r.playToClient(com.mmmo.desaria.ArmsRiftPayload.TYPE, com.mmmo.desaria.ArmsRiftPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.armsRift(payload)));
        r.playToClient(com.mmmo.desaria.DomainFxPayload.TYPE, com.mmmo.desaria.DomainFxPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.domainFx(payload)));
        r.playToClient(com.mmmo.desaria.morph.MorphPayload.TYPE, com.mmmo.desaria.morph.MorphPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.morph(payload)));
        r.playToClient(com.mmmo.skill.fx.StuckBladePayload.TYPE, com.mmmo.skill.fx.StuckBladePayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.stuckBlade(payload)));
        r.playToClient(com.mmmo.desaria.morph.MorphAnimPayload.TYPE, com.mmmo.desaria.morph.MorphAnimPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.morphAnim(payload)));
        r.playToServer(com.mmmo.desaria.DesariaActionPayload.TYPE, com.mmmo.desaria.DesariaActionPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) com.mmmo.desaria.Desarias.act(player, payload.kind(), payload.index(), payload.text());
        }));
        r.playToClient(com.mmmo.skill.SkillLoadoutPayload.TYPE, com.mmmo.skill.SkillLoadoutPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.skillLoadout(payload)));
        r.playToServer(com.mmmo.skill.SkillEditPayload.TYPE, com.mmmo.skill.SkillEditPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) com.mmmo.skill.SkillLoadout.act(player, payload.kind(), payload.skill(), payload.slot());
        }));
        r.playToClient(com.mmmo.skill.fx.SkillFxPayload.TYPE, com.mmmo.skill.fx.SkillFxPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.skillFx(payload)));
        r.playToClient(com.mmmo.skill.fx.WardPayload.TYPE, com.mmmo.skill.fx.WardPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.ward(payload)));
        r.playToClient(com.mmmo.skill.fx.SkillShowPayload.TYPE, com.mmmo.skill.fx.SkillShowPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.skillShow(payload)));
        r.playToClient(com.mmmo.mob.fx.MobFxPayload.TYPE, com.mmmo.mob.fx.MobFxPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.mobFx(payload)));
        r.playToClient(com.mmmo.world.FacilityFrontsPayload.TYPE, com.mmmo.world.FacilityFrontsPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.facilityFronts(payload)));
        r.playToClient(com.mmmo.combat.buff.BuffFxPayload.TYPE, com.mmmo.combat.buff.BuffFxPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.buffFx(payload)));
        r.playToClient(com.mmmo.mob.fx.PullPayload.TYPE, com.mmmo.mob.fx.PullPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.pull(payload)));
        // 砦の破壊モード: クライアント → サーバーは切り替えの合図、サーバー → 本人は今の状態
        r.playBidirectional(com.mmmo.world.FortBuildPayload.TYPE, com.mmmo.world.FortBuildPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.flow().isServerbound()) {
                if (ctx.player() instanceof ServerPlayer player) com.mmmo.world.FortBuild.toggle(player);
            } else ClientHooks.fortBuild(payload);
        }));
        r.playToClient(com.mmmo.world.AshEndingPayload.TYPE, com.mmmo.world.AshEndingPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.ashEnding(payload)));
        r.playToClient(com.mmmo.mob.BossGuidePayload.TYPE, com.mmmo.mob.BossGuidePayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.bossGuide(payload)));
        r.playToClient(com.mmmo.world.RaidIntroPayload.TYPE, com.mmmo.world.RaidIntroPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.raidIntro(payload)));
        r.playToClient(com.mmmo.mob.fx.TelegraphPayload.TYPE, com.mmmo.mob.fx.TelegraphPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.telegraph(payload)));
        r.playToClient(com.mmmo.party.ClanStatePayload.TYPE, com.mmmo.party.ClanStatePayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ClientHooks.clanState(payload)));
        r.playToServer(com.mmmo.party.ClanActionPayload.TYPE, com.mmmo.party.ClanActionPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) com.mmmo.party.Clans.act(player, payload.kind(), payload.target(), payload.name());
        }));
    }
}
