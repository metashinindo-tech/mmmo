package com.mmmo.client;

import com.mmmo.combat.hit.DamageNumberPayload;
import com.mmmo.client.fx.HitFxClient;
import com.mmmo.combat.hit.HitFxPayload;
import com.mmmo.npc.DialoguePayload;
import com.mmmo.playerclass.PlayerRpgPayload;
import com.mmmo.quest.QuestSyncPayload;
import com.mmmo.skill.SkillStatePayload;

/**
 * サーバーと共通のコードから、クライアントの処理を呼ぶ入口。クライアント側でだけ呼ぶこと。
 * 共通のコード(通信の受け口など)は、描画・画面のクラスを直接呼ばず、必ずここを通す。
 */
public final class ClientHooks {

    private ClientHooks() {}

    /** 本人の RPG の記録(HUD と画面用)。 */
    public static void playerRpg(PlayerRpgPayload payload) {
        ClientPlayerRpg.set(payload);
    }

    /** パーティの顔ぶれ。 */
    public static void partyState(com.mmmo.party.PartyStatePayload payload) {
        ClientParty.set(payload);
    }

    /** 仲間の動く値。 */
    public static void partyVitals(com.mmmo.party.PartyVitalsPayload payload) {
        ClientParty.setVitals(payload);
    }

    /** 全体地図に出す情報。 */
    public static void mapInfo(com.mmmo.world.MapInfoPayload payload) {
        ClientMapInfo.set(payload);
    }

    /** デザリアの状態。 */
    public static void riftStrike(com.mmmo.skill.fx.RiftStrikePayload payload) {
        com.mmmo.client.fx.ArmsRiftRender.strike(payload);
    }

    public static void armsRift(com.mmmo.desaria.ArmsRiftPayload payload) {
        com.mmmo.client.fx.ArmsRiftRender.add(payload);
    }

    public static void domainFx(com.mmmo.desaria.DomainFxPayload payload) {
        com.mmmo.client.fx.DomainRender.set(payload);
    }

    public static void morph(com.mmmo.desaria.morph.MorphPayload payload) {
        com.mmmo.client.fx.MorphRender.set(payload);
    }

    public static void morphAnim(com.mmmo.desaria.morph.MorphAnimPayload payload) {
        com.mmmo.client.fx.MorphRender.anim(payload);
    }

    public static void desaria(com.mmmo.desaria.DesariaPayload payload) {
        ClientDesaria.set(payload);
    }

    /** クランの状態。 */
    public static void clanState(com.mmmo.party.ClanStatePayload payload) {
        ClientClan.set(payload);
    }

    /** 訪れた転移地点。 */
    public static void explore(com.mmmo.world.ExplorePayload payload) {
        ClientExplore.set(payload.found());
    }

    public static void travel(com.mmmo.world.TravelStatePayload payload) {
        ClientTravel.set(payload.visited());
    }

    /** 所持金。 */
    public static void wallet(com.mmmo.economy.WalletPayload payload) {
        ClientWallet.set(payload.vel());
    }

    /** 生産盤の状態(開く・更新)。 */
    public static void marketState(com.mmmo.economy.market.MarketStatePayload payload) {
        com.mmmo.client.ui.MarketScreen.show(payload);
    }

    public static void skillFx(com.mmmo.skill.fx.SkillFxPayload payload) {
        com.mmmo.client.fx.SkillFxClient.play(payload);
    }

    public static void ward(com.mmmo.skill.fx.WardPayload payload) {
        com.mmmo.client.fx.WardRender.set(payload);
    }

    public static void skillShow(com.mmmo.skill.fx.SkillShowPayload payload) {
        com.mmmo.client.fx.SkillShows.play(payload);
    }

    public static void loadoutState(com.mmmo.house.LoadoutStatePayload payload) {
        com.mmmo.client.ui.LoadoutScreen.show(payload);
    }

    public static void tradeState(com.mmmo.economy.trade.TradeStatePayload payload) {
        com.mmmo.client.ui.TradeScreen.state(payload);
    }

    /** 生産の素材の説明(製作台の外の説明用)。 */
    public static void materialInfo(com.mmmo.craft.MaterialInfoPayload payload) {
        com.mmmo.client.MaterialTooltip.set(payload);
    }

    public static void craftState(com.mmmo.craft.CraftStatePayload payload) {
        com.mmmo.client.ui.CraftScreen.show(payload);
    }

    /** 鍛冶のミニゲームを始める(2026-12-11)。 */
    public static void forgeStart(com.mmmo.craft.forge.ForgeStartPayload payload) {
        com.mmmo.client.ui.ForgeScreen.open(payload);
    }

    /** 鍛冶のミニゲームの結果。 */
    public static void forgeResult(com.mmmo.craft.forge.ForgeResultPayload payload) {
        com.mmmo.client.ui.ForgeScreen.result(payload);
    }

    /** 生産盤の見込み。 */
    public static void craftPreview(com.mmmo.craft.CraftPreviewPayload payload) {
        com.mmmo.client.ui.CraftScreen.preview(payload);
    }

    /** 鑑定でレア以上が出た(演出)。 */
    public static void ownDrop(com.mmmo.loot.OwnDropPayload payload) {
        com.mmmo.client.fx.OwnDropGlow.add(payload.entityId());
    }

    public static void identifyReveal(com.mmmo.economy.IdentifyRevealPayload payload) {
        com.mmmo.client.fx.IdentifyReveal.start(payload.stack());
    }

    /** 店の状態(開く・更新)。 */
    public static void shop(com.mmmo.economy.ShopStatePayload payload) {
        com.mmmo.client.ui.ShopScreen.show(payload);
    }

    /** パッシブ(パッシブの画面)。 */
    public static void passives(com.mmmo.passive.PassivePayload payload) {
        com.mmmo.client.ClientPassives.set(payload);
    }

    /** スキルボード(2026-12-06)。 */
    public static void board(com.mmmo.skillboard.BoardStatePayload payload) {
        com.mmmo.client.ui.SkillBoardScreen.set(payload);
        if (net.minecraft.client.Minecraft.getInstance().screen instanceof com.mmmo.client.ui.PassiveScreen ps) ps.refresh();   // 「ボード」の札(2026-12-08)
    }

    /** 職の極め(状態の頁)。 */
    public static void mastery(com.mmmo.playerclass.MasteryPayload payload) {
        com.mmmo.client.ClientMastery.set(payload);
    }

    /** 銀行の画面(倉庫の頁・素材倉庫)。 */
    public static void bank(com.mmmo.economy.BankStatePayload payload) {
        com.mmmo.client.ui.BankScreen.show(payload);
    }

    /** 魔物の図録を開く。 */
    public static void bestiary(com.mmmo.world.BestiaryPayload payload) {
        com.mmmo.client.ui.BestiaryScreen.show(payload);
    }

    /** 酒場の卓の自分の手札。 */
    public static void cardHand(com.mmmo.tavern.CardHandPayload payload) {
        com.mmmo.client.tavern.ClientCardHands.set(payload);
    }

    /** 本人の称号(称号の画面用)。 */
    public static void titleState(com.mmmo.title.TitleStatePayload payload) {
        ClientTitles.set(payload);
    }

    /** 燃える前の都の札。 */
    public static void ruinsState(com.mmmo.world.ruins.RuinsStatePayload payload) {
        com.mmmo.client.ui.hud.RuinsHud.accept(payload);
    }

    /** 遺跡で 1 つ選ぶ画面。 */
    public static void ruinsPick(com.mmmo.world.ruins.RuinsPickPayload payload) {
        net.minecraft.client.Minecraft.getInstance().setScreen(new com.mmmo.client.ui.RuinsPickScreen(payload));
    }

    public static void memoryState(com.mmmo.world.MemoryStatePayload payload) {
        com.mmmo.client.ui.hud.MemoryHud.accept(payload);
    }

    /** 依頼の場面の印と棒。 */
    public static void sceneView(com.mmmo.quest.SceneViewPayload payload) {
        com.mmmo.client.fx.SceneFx.accept(payload);
    }

    /** 死んだ時に失った物(やられた時の画面)。 */
    public static void deathInfo(com.mmmo.playerclass.DeathInfoPayload payload) {
        com.mmmo.client.ui.menu.DeathPage.info(payload);
    }

    /** あるプレイヤーの頭上の称号。 */
    public static void titleShow(com.mmmo.title.TitleShowPayload payload) {
        ClientTitles.show(payload.player(), payload.id());
    }

    /** 奇行スキル(メニューの表示用)。 */
    public static void quirks(com.mmmo.quirk.QuirkPayload payload) {
        ClientQuirks.set(payload);
    }

    /** ギルドの掲示板の状態(開く・更新)。 */
    public static void casino(com.mmmo.casino.CasinoStatePayload payload) {
        com.mmmo.client.fx.SlotReels.coins(payload.coins());
        com.mmmo.client.ui.CasinoScreen.show(payload);
    }

    public static void roulette(com.mmmo.casino.table.RouletteStatePayload payload) {
        com.mmmo.client.casino.TableRender.accept(payload);
    }

    public static void mimic(com.mmmo.casino.table.MimicStatePayload payload) {
        com.mmmo.client.casino.TableRender.accept(payload);
    }

    public static void pachinko(com.mmmo.casino.pachinko.PachinkoPayload payload) {
        com.mmmo.client.casino.PachinkoRender.accept(payload);
    }

    public static void pool(com.mmmo.casino.table.PoolStatePayload payload) {
        com.mmmo.client.casino.TableRender.accept(payload);
    }

    public static void cardTable(com.mmmo.casino.table.CardTableStatePayload payload) {
        com.mmmo.client.casino.TableRender.accept(payload);
    }

    public static void slot(com.mmmo.casino.SlotStatePayload payload) {
        com.mmmo.client.fx.SlotReels.accept(payload);
    }

    public static void guild(com.mmmo.guild.GuildStatePayload payload) {
        com.mmmo.client.ui.GuildScreen.show(payload);
    }

    /** 受けているギルドの依頼と進み(追跡に出す)。 */
    public static void guildTrack(com.mmmo.guild.GuildTrackPayload payload) {
        ClientGuild.set(payload);
    }

    /** 会話の場面(開く・進める・閉じる)。 */
    public static void dialogue(DialoguePayload payload) {
        com.mmmo.client.ui.DialogueScreen.show(payload);
    }

    /** 受けている依頼。 */
    public static void quests(QuestSyncPayload payload) {
        ClientQuests.set(payload);
    }

    /** 地域の記録の画面を開く。 */
    public static void record(com.mmmo.world.RecordPayload payload) {
        net.minecraft.client.Minecraft.getInstance().setScreen(new com.mmmo.client.ui.RecordScreen(payload));
    }

    /** 火の玉・火の矢の尾(MagicBolt のクライアントの毎回の処理から)。 */
    /** 投刃士の刺さった刃(client/fx/StuckBlades)。 */
    public static void stuckBlade(com.mmmo.skill.fx.StuckBladePayload p) {
        com.mmmo.client.fx.StuckBlades.receive(p);
    }

    public static void boltTrail(com.mmmo.combat.shot.MagicBolt bolt, net.minecraft.world.phys.Vec3 from, net.minecraft.world.phys.Vec3 to) {
        switch (bolt.style()) {
            case com.mmmo.combat.shot.MagicBolt.STYLE_FIREBALL -> {
                // Iron's Spells のファイアーボールと同じ煙の尾(MagicFireball.trailParticles と同じ出し方。2026-11-24)
                net.minecraft.world.phys.Vec3 v = bolt.getDeltaMovement();
                int count = net.minecraft.util.Mth.clamp((int) (v.lengthSqr() * 2.0), 1, 4);
                for (int i = 0; i < count; i++) {
                    float f = (float) i / count;
                    double r = bolt.getBbHeight() * 0.2;
                    net.minecraft.world.phys.Vec3 p = from.lerp(to, f).add((bolt.getRandom().nextDouble() - 0.5) * 2 * r, bolt.getBbHeight() * 0.5 + (bolt.getRandom().nextDouble() - 0.5) * 2 * r,
                            (bolt.getRandom().nextDouble() - 0.5) * 2 * r);
                    bolt.level().addParticle(io.redspace.ironsspellbooks.util.ParticleHelper.FIERY_SMOKE, true, p.x, p.y, p.z, 0, 0, 0);
                }
            }
            case com.mmmo.combat.shot.MagicBolt.STYLE_CARD -> com.mmmo.client.fx.Blaze.cardTrail(bolt, from, to);
            // 吟遊詩人の音符(2026-11-25): バニラの音符の粒を飛ぶ線の上に(色は時刻で巡る)
            case com.mmmo.combat.shot.MagicBolt.STYLE_WAVE -> com.mmmo.client.fx.WaveRender.trail(bolt, from, to);   // 魔剣士の衝撃波(2026-11-25)
            case com.mmmo.combat.shot.MagicBolt.STYLE_NOTE -> bolt.level().addParticle(net.minecraft.core.particles.ParticleTypes.NOTE, to.x, to.y + bolt.getBbHeight() * 0.5, to.z, (bolt.tickCount % 24) / 24.0, 0, 0);
            default -> com.mmmo.client.fx.Blaze.boltTrail(bolt, from, to, com.mmmo.client.fx.MagicBoltRenderer.orbSize(bolt));
        }
    }

    /** 砦と攻城戦の状態(open なら砦の画面を開く・開いていれば描き直す)。 */
    public static void forts(com.mmmo.world.FortStatePayload payload) {
        ClientForts.set(payload);
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (payload.open() && !(mc.screen instanceof com.mmmo.client.ui.FortScreen)) mc.setScreen(new com.mmmo.client.ui.FortScreen());
    }

    /** 案内本を開く。 */
    /** 募集の掲示板の中身(party/Recruits)。 */
    public static void recruitState(com.mmmo.party.RecruitStatePayload p) {
        com.mmmo.client.ui.RecruitScreen.receive(p);
    }

    /** キャラを選ぶ画面(playerclass/Characters.menu から。2026-11-29)。 */
    public static void characterState(com.mmmo.playerclass.CharacterStatePayload payload) {
        net.minecraft.client.Minecraft.getInstance().setScreen(new com.mmmo.client.ui.CharacterScreen(payload));
    }

    /** 転職の巻物の画面(playerclass/ClassScrollItem から)。 */
    public static void openClassScroll() {
        net.minecraft.client.Minecraft.getInstance().setScreen(new com.mmmo.client.ui.ClassScrollScreen());
    }

    public static void openGuide() {
        net.minecraft.client.Minecraft.getInstance().setScreen(new com.mmmo.client.ui.GuideScreen());
    }

    /** 本人のスキルの状態(HUD 用)。 */
    public static void skillState(SkillStatePayload payload) {
        ClientSkillState.set(payload);
    }

    /** ダメージ数値。 */
    public static void damageNumber(DamageNumberPayload payload) {
        com.mmmo.client.fx.DamageNumberFx.add(payload);
    }

    /** 死に際の灰(倒れた敵が頭から順に灰になって崩れる)。deathTime ごとに呼ぶ。 */
    public static void deathAsh(net.minecraft.world.entity.LivingEntity entity, int deathTime) {
        com.mmmo.client.fx.DeathAshFx.tick(entity, deathTime);
    }

    /** 打撃演出(閃光・輪・火花・音・ヒットストップ・カメラの揺れ)。 */
    public static void hitFx(HitFxPayload payload) {
        com.mmmo.client.fx.book.BookShows.blow(payload.attacker(), payload.target());
        HitFxClient.play(payload);
    }

    /** 引き寄せる場(渦潮など)。 */
    public static void pull(com.mmmo.mob.fx.PullPayload payload) {
        com.mmmo.client.fx.PullClient.start(payload);
    }

    /** 施設の入口の浮き文字の場所。 */
    public static void facilityFronts(com.mmmo.world.FacilityFrontsPayload payload) {
        com.mmmo.client.fx.FacilityLabels.accept(payload);
    }

    /** プレイヤーの強化の演出。 */
    public static void buffFx(com.mmmo.combat.buff.BuffFxPayload payload) {
        com.mmmo.client.fx.BuffFxClient.accept(payload);
    }

    /** 敵の技のエフェクト。 */
    public static void mobFx(com.mmmo.mob.fx.MobFxPayload payload) {
        com.mmmo.client.fx.MobFxClient.play(payload);
    }

    /** 攻撃の予兆の赤いエリア。 */
    public static void fortBuild(com.mmmo.world.FortBuildPayload payload) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.player != null) com.mmmo.world.FortBuild.setClient(mc.player.getUUID(), payload.on());
    }

    public static void ashEnding(com.mmmo.world.AshEndingPayload payload) {
        com.mmmo.client.ui.hud.AshEnding.start(payload);
    }

    /** ボスの戦いの案内(mob/BossGuidePayload)。 */
    public static void bossGuide(com.mmmo.mob.BossGuidePayload payload) {
        com.mmmo.client.ui.hud.BossGuideHud.push(payload.id());
    }

    public static void raidIntro(com.mmmo.world.RaidIntroPayload payload) {
        com.mmmo.client.ui.hud.RaidIntroHud.start(payload);
        com.mmmo.client.audio.Bgm.raidStarted(payload.boss());
    }

    public static void telegraph(com.mmmo.mob.fx.TelegraphPayload payload) {
        com.mmmo.client.fx.TelegraphFx.accept(payload);
    }

    /** スキルの割り当て(メニューのスキルの頁)。 */
    public static void skillLoadout(com.mmmo.skill.SkillLoadoutPayload payload) {
        ClientSkillLoadout.set(payload);
    }

    /** 鎧装型の防具の形の提供元(GearArmorItem.createGeoRenderer。纏っていない人は null = バニラの形)。 */
    public static software.bernie.geckolib.animatable.client.GeoRenderProvider desariaArmorProvider() {
        return new software.bernie.geckolib.animatable.client.GeoRenderProvider() {
            private DesariaArmorRenderer renderer;
            private GearArmorRenderer gear;

            @Override
            public <T extends net.minecraft.world.entity.LivingEntity> net.minecraft.client.model.HumanoidModel<?> getGeoArmorRenderer(T entity, net.minecraft.world.item.ItemStack stack, net.minecraft.world.entity.EquipmentSlot slot, net.minecraft.client.model.HumanoidModel<T> original) {
                // 鎧装型を纏っている人は Fantasy Armor の組、ほかは品の見た目の立体(依頼者の指示 2026-11-17)
                if (DesariaArmorRenderer.setOf(entity) == null) {
                    if (gear == null) gear = new GearArmorRenderer();
                    return gear;
                }
                if (renderer == null) renderer = new DesariaArmorRenderer();
                if (gear == null) gear = new GearArmorRenderer();
                renderer.under = gear;   // 次元の狭間がくぐる間の下の防具(2026-11-25)
                return renderer;
            }
        };
    }
}
