package com.mmmo.core;

import com.mmmo.Mmmo;
import com.mmmo.core.balance.Baseline;
import com.mmmo.playerclass.ClassDef;
import com.mmmo.playerclass.ClassDefs;
import com.mmmo.playerclass.PlayerRpg;
import com.mmmo.playerclass.Progression;
import com.mmmo.playerclass.Stat;
import com.mmmo.core.balance.GearRarity;
import com.mmmo.loot.GearGen;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * 管理用のコマンド(権限 2)。/mmmo fx &lt;種類&gt; [大きさ]・/mmmo area &lt;形&gt;(見た目の確認用)、/mmmo class &lt;クラス&gt;、/mmmo job &lt;上級職|none&gt;、/mmmo level &lt;レベル&gt;、/mmmo exp &lt;量&gt;、/mmmo status。
 * 遊びの中での入手経路(ギルド登録など)が出来るまでの確認用も兼ねる。
 */
@EventBusSubscriber(modid = Mmmo.MOD_ID)
public final class ModCommands {

    private ModCommands() {}

    @SubscribeEvent
    public static void onRegister(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal(Mmmo.MOD_ID).requires(s -> s.hasPermission(2))
                .then(Commands.literal("class").then(Commands.argument("class", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(ClassDefs.LOADER.all().keySet().stream().map(id -> id.getPath()), b))
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            String id = StringArgumentType.getString(ctx, "class");
                            if (!Progression.assignClass(player, id)) {
                                ctx.getSource().sendFailure(Component.translatable("commands.mmmo.class.unknown", id));
                                return 0;
                            }
                            return status(ctx.getSource(), player);
                        })))
                .then(Commands.literal("job").then(Commands.argument("job", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(java.util.stream.Stream.concat(java.util.stream.Stream.of("none"),
                                com.mmmo.playerclass.JobDefs.LOADER.all().keySet().stream().map(id -> id.getPath())), b))
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            String id = StringArgumentType.getString(ctx, "job");
                            com.mmmo.playerclass.JobDef.Problem problem = Progression.setJob(player, "none".equals(id) ? "" : id, true);   // コマンドは条件を見ない
                            if (problem != com.mmmo.playerclass.JobDef.Problem.NONE) {
                                ctx.getSource().sendFailure(Component.translatable("commands.mmmo.job." + problem.name().toLowerCase(java.util.Locale.ROOT), id));
                                return 0;
                            }
                            return status(ctx.getSource(), player);
                        })))
                .then(Commands.literal("level").then(Commands.argument("level", IntegerArgumentType.integer(1))
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            Progression.setLevel(player, IntegerArgumentType.getInteger(ctx, "level"));
                            return status(ctx.getSource(), player);
                        })))
                .then(Commands.literal("exp").then(Commands.argument("amount", LongArgumentType.longArg(1))
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            Progression.addExp(player, LongArgumentType.getLong(ctx, "amount"));
                            return status(ctx.getSource(), player);
                        })))
                .then(Commands.literal("stat")
                        .then(Commands.literal("hatch").executes(ctx -> desaria(ctx.getSource(), com.mmmo.desaria.Desarias.forced(() -> com.mmmo.desaria.Desarias.hatch(ctx.getSource().getPlayerOrException())))))
                        .then(Commands.literal("form").then(Commands.argument("form", StringArgumentType.greedyString())
                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(java.util.Arrays.stream(com.mmmo.desaria.Form.values()).map(com.mmmo.desaria.Form::id), b))
                                .executes(ctx -> desaria(ctx.getSource(), com.mmmo.desaria.Desarias.forced(() -> com.mmmo.desaria.Desarias.chooseForm(ctx.getSource().getPlayerOrException(), StringArgumentType.getString(ctx, "form")))))))
                        .then(Commands.literal("exp").then(Commands.argument("amount", IntegerArgumentType.integer(1)).executes(ctx -> {
                            com.mmmo.desaria.Desarias.onExp(ctx.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(ctx, "amount"));
                            com.mmmo.desaria.Desarias.sync(ctx.getSource().getPlayerOrException());
                            return desaria(ctx.getSource(), com.mmmo.desaria.Desarias.Result.OK);
                        })))
                        .then(Commands.literal("reset").executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            Progression.resetStats(player, false);
                            return stats(ctx.getSource(), player);
                        }))
                        .then(Commands.argument("stat", StringArgumentType.word())
                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(java.util.Arrays.stream(Stat.values()).map(Stat::id), b))
                                .then(Commands.argument("amount", IntegerArgumentType.integer(1)).executes(ctx -> {
                                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                                    String id = StringArgumentType.getString(ctx, "stat");
                                    Stat stat = java.util.Arrays.stream(Stat.values()).filter(s -> s.id().equals(id)).findFirst().orElse(null);
                                    if (!Progression.allocate(player, stat, IntegerArgumentType.getInteger(ctx, "amount"), true)) {
                                        ctx.getSource().sendFailure(Component.translatable("commands.mmmo.stat.failed"));
                                        return 0;
                                    }
                                    return stats(ctx.getSource(), player);
                                }))))
                .then(Commands.literal("board").then(Commands.argument("board", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(com.mmmo.guild.Guild.LOADER.all().keySet().stream().map(net.minecraft.resources.ResourceLocation::getPath), b))
                        .executes(ctx -> com.mmmo.guild.Guild.open(ctx.getSource().getPlayerOrException(), StringArgumentType.getString(ctx, "board")) ? 1 : 0)))
                .then(Commands.literal("escort").then(Commands.argument("dest", StringArgumentType.word()).then(Commands.argument("mob", StringArgumentType.word()).then(Commands.argument("level", IntegerArgumentType.integer(1, 100))
                        .executes(ctx -> com.mmmo.guild.Guild.takeEscort(ctx.getSource().getPlayerOrException(), StringArgumentType.getString(ctx, "dest"), StringArgumentType.getString(ctx, "mob"), IntegerArgumentType.getInteger(ctx, "level")) ? 1 : 0)))))
                .then(Commands.literal("peddler").then(Commands.argument("region", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(com.mmmo.economy.Peddlers.LOADER.all().keySet().stream().map(net.minecraft.resources.ResourceLocation::getPath), b))
                        .executes(ctx -> {
                            String r = StringArgumentType.getString(ctx, "region");
                            var spot = com.mmmo.economy.Peddlers.spot(r, com.mmmo.economy.Peddlers.period(ctx.getSource().getLevel()));
                            if (spot != null) ctx.getSource().sendSuccess(() -> Component.literal("peddler " + r + ": " + spot.x() + ", " + spot.z()), false);
                            return com.mmmo.economy.Peddlers.open(ctx.getSource().getPlayerOrException(), r) ? 1 : 0;
                        })))
                .then(Commands.literal("morph").then(Commands.argument("kind", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(java.util.Arrays.stream(com.mmmo.desaria.morph.MorphKind.values()).map(k -> k.id), b))
                        .executes(ctx -> {
                            String id = StringArgumentType.getString(ctx, "kind");
                            if (id.equals("off")) {
                                com.mmmo.desaria.morph.Morphs.clear(ctx.getSource().getPlayerOrException());
                                return 1;
                            }
                            for (var k : com.mmmo.desaria.morph.MorphKind.values())
                                if (k.id.equals(id)) return com.mmmo.desaria.morph.Morphs.debugStart(ctx.getSource().getPlayerOrException(), k) ? 1 : 0;
                            return 0;
                        })))
                .then(Commands.literal("vel").then(Commands.argument("amount", LongArgumentType.longArg(0))
                        .executes(ctx -> {
                            com.mmmo.economy.Money.set(ctx.getSource().getPlayerOrException(), LongArgumentType.getLong(ctx, "amount"));
                            return 1;
                        })))
                // 確認用: 必殺のゲージを満たす(スキル 1 が必殺技に変わるのを見る。2026-11-19)
                .then(Commands.literal("gauge").executes(ctx -> {
                    com.mmmo.skill.SkillRunner.setGauge(ctx.getSource().getPlayerOrException(), com.mmmo.skill.SkillRunner.GAUGE_MAX);
                    return 1;
                }))
                // 確認用: 飛竜の角笛を渡し、騎乗用のワイバーンを呼んで乗る(入手の方法は依頼者が未決。2026-11-21)
                // 確認用: 渡し守の舟に乗る(灯の依頼の条件を飛ばす。world/AshFerry。2026-11-30)
                .then(Commands.literal("ashferry").executes(ctx -> {
                    var p = ctx.getSource().getPlayerOrException();
                    p.setData(com.mmmo.core.registry.ModAttachments.QUESTS, com.mmmo.quest.QuestRunner.log(p).with(com.mmmo.world.AshFerry.NEED_QUEST,
                            new com.mmmo.quest.QuestLog.Entry(com.mmmo.quest.QuestLog.DONE, java.util.List.of())));
                    return com.mmmo.world.AshFerry.ride(p) ? 1 : 0;
                }).then(Commands.literal("auto").executes(ctx -> {   // 上手な漕ぎ手に任せる(演出を最後まで見る)
                    var p = ctx.getSource().getPlayerOrException();
                    p.setData(com.mmmo.core.registry.ModAttachments.QUESTS, com.mmmo.quest.QuestRunner.log(p).with(com.mmmo.world.AshFerry.NEED_QUEST,
                            new com.mmmo.quest.QuestLog.Entry(com.mmmo.quest.QuestLog.DONE, java.util.List.of())));
                    boolean ok = com.mmmo.world.AshFerry.ride(p);
                    if (ok) com.mmmo.world.AshFerry.autopilot(p);
                    return ok ? 1 : 0;
                })))
                .then(Commands.literal("ashking").executes(ctx -> ashKing(ctx.getSource().getPlayerOrException())))
                .then(Commands.literal("wyvern").executes(ctx -> {
                    var p = ctx.getSource().getPlayerOrException();
                    if (!com.mmmo.mount.Wyverns.hasWhistle(p)) p.getInventory().add(new net.minecraft.world.item.ItemStack(com.mmmo.core.registry.ModItems.WYVERN_WHISTLE.get()));
                    var w = com.mmmo.mount.Wyverns.summon(p, p.blockPosition());
                    if (w != null) p.startRiding(w);
                    return w != null ? 1 : 0;
                }))
                .then(Commands.literal("mount")
                        .then(Commands.literal("ride").executes(ctx -> {
                            var p = ctx.getSource().getPlayerOrException();
                            var stack = p.getMainHandItem();
                            com.mmmo.mount.MountRecord rec;
                            if (stack.is(com.mmmo.core.registry.ModItems.MOUNT_WHISTLE.get())) rec = com.mmmo.mount.Mounts.ensure(p, stack);
                            else {
                                // 笛を持っていなければ、鹿毛の馬の笛を渡す
                                rec = com.mmmo.mount.MountRecord.fresh(com.mmmo.mount.MountRules.COATS.get(4));
                                stack = new net.minecraft.world.item.ItemStack(com.mmmo.core.registry.ModItems.MOUNT_WHISTLE.get());
                                stack.set(com.mmmo.core.registry.ModDataComponents.MOUNT.get(), rec);
                                p.getInventory().add(stack);
                            }
                            var m = com.mmmo.mount.Mounts.summon(p, rec, p.blockPosition());
                            if (m != null) m.ride(p);
                            return m != null ? 1 : 0;
                        }))
                        .then(Commands.literal("points").then(Commands.argument("amount", IntegerArgumentType.integer(1, 100000)).executes(ctx -> {
                            var p = ctx.getSource().getPlayerOrException();
                            var m = com.mmmo.mount.Mounts.active(p);
                            int n = IntegerArgumentType.getInteger(ctx, "amount");
                            return m != null && com.mmmo.mount.Mounts.edit(p, m.mountId(), r -> r.withPoints(r.points() + n, r.distance())) != null ? 1 : 0;
                        })))
                        .then(Commands.literal("star").then(Commands.argument("star", IntegerArgumentType.integer(1, com.mmmo.mount.MountRules.MAX_STAR)).executes(ctx -> {
                            var p = ctx.getSource().getPlayerOrException();
                            var m = com.mmmo.mount.Mounts.active(p);
                            int st = IntegerArgumentType.getInteger(ctx, "star");
                            return m != null && com.mmmo.mount.Mounts.edit(p, m.mountId(), r -> r.withStar(st)) != null ? 1 : 0;
                        })))
                        .then(Commands.literal("away").executes(ctx -> {
                            com.mmmo.mount.Mounts.recall(ctx.getSource().getPlayerOrException());
                            return 1;
                        })))
                // 確認用: カジノの画面(exchange・prize)と、コインを足す
                .then(Commands.literal("casino").then(Commands.argument("view", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(java.util.List.of("exchange", "prize"), b))
                        .executes(ctx -> {
                            net.minecraft.server.level.ServerPlayer p = ctx.getSource().getPlayerOrException();
                            String v = StringArgumentType.getString(ctx, "view");
                            com.mmmo.casino.Casino.openCounter(p, v.equals("prize") ? com.mmmo.casino.Casino.VIEW_PRIZE : com.mmmo.casino.Casino.VIEW_EXCHANGE);
                            return 1;
                        }))
                        // 確認用: 次のスロットの出目を決めておく(リーチと当たりの演出を見る。2026-11-26)
                        .then(Commands.literal("force").then(Commands.argument("a", IntegerArgumentType.integer(0, 5))
                                .then(Commands.argument("b", IntegerArgumentType.integer(0, 5)).then(Commands.argument("c", IntegerArgumentType.integer(0, 5))
                                        .executes(ctx -> {
                                            com.mmmo.casino.Casino.FORCED.put(ctx.getSource().getPlayerOrException().getUUID(), new int[] {
                                                    IntegerArgumentType.getInteger(ctx, "a"), IntegerArgumentType.getInteger(ctx, "b"), IntegerArgumentType.getInteger(ctx, "c")});
                                            return 1;
                                        })
                                        // 演出の脚本も決める(casino/SlotShow の詰めた値。2026-11-27)
                                        .then(Commands.argument("show", IntegerArgumentType.integer(0, 1023)).executes(ctx -> {
                                            java.util.UUID id = ctx.getSource().getPlayerOrException().getUUID();
                                            com.mmmo.casino.Casino.FORCED.put(id, new int[] {
                                                    IntegerArgumentType.getInteger(ctx, "a"), IntegerArgumentType.getInteger(ctx, "b"), IntegerArgumentType.getInteger(ctx, "c")});
                                            com.mmmo.casino.Casino.FORCED_SHOW.put(id, IntegerArgumentType.getInteger(ctx, "show"));
                                            return 1;
                                        })))))))
                .then(Commands.literal("coins").then(Commands.argument("amount", IntegerArgumentType.integer(1, 1000000))
                        .executes(ctx -> {
                            com.mmmo.casino.Casino.addCoins(ctx.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(ctx, "amount"));
                            return 1;
                        })))
                .then(Commands.literal("merit").then(Commands.argument("amount", IntegerArgumentType.integer(1, 100000))
                        .executes(ctx -> {
                            com.mmmo.guild.Guild.addMerit(ctx.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(ctx, "amount"));
                            return 1;
                        })))
                .then(Commands.literal("event")
                        .then(Commands.literal("start").then(Commands.argument("id", StringArgumentType.word())
                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(com.mmmo.world.event.WorldEvents.LOADER.all().keySet().stream().map(net.minecraft.resources.ResourceLocation::getPath), b))
                                .executes(ctx -> com.mmmo.world.event.WorldEvents.start(ctx.getSource().getLevel(), StringArgumentType.getString(ctx, "id"), com.mmmo.world.event.WorldEvents.WARN / 6) ? 1 : 0)))
                        .then(Commands.literal("grow").then(Commands.argument("id", StringArgumentType.word()).then(Commands.argument("stage", IntegerArgumentType.integer(0, com.mmmo.world.event.WorldEvents.GROW_MAX))
                                .executes(ctx -> {
                                    com.mmmo.world.event.EventRecords.get(ctx.getSource().getServer()).setGrowth(StringArgumentType.getString(ctx, "id"), IntegerArgumentType.getInteger(ctx, "stage"));
                                    return 1;
                                }))))
                        .then(Commands.literal("stop").executes(ctx -> {
                            com.mmmo.world.event.WorldEvents.reset(ctx.getSource().getLevel());
                            return 1;
                        })))
                .then(Commands.literal("ruins").then(Commands.literal("give").then(Commands.argument("name", StringArgumentType.word())   // 遺跡の加護・呪いの試し
                        .executes(ctx -> com.mmmo.world.ruins.Ruins.hand(ctx.getSource().getPlayerOrException(), StringArgumentType.getString(ctx, "name")) ? 1 : 0)))
                        .then(Commands.argument("depth", IntegerArgumentType.integer(1, 200))   // 変遷する遺跡の試し: 深さ・部屋の種類・主題
                        .then(Commands.argument("kind", StringArgumentType.word()).then(Commands.argument("theme", StringArgumentType.word())
                                .executes(ctx -> com.mmmo.world.ruins.Ruins.go(ctx.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(ctx, "depth"), StringArgumentType.getString(ctx, "kind"), StringArgumentType.getString(ctx, "theme")) ? 1 : 0)))))
                .then(Commands.literal("trick")   // 洞窟の仕掛けの試し: 始まりの所へ行く・休みを無くす
                        .then(Commands.literal("go").then(Commands.argument("cave", StringArgumentType.word())
                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(com.mmmo.world.EldaCaves.EVERY.stream().map(com.mmmo.world.EldaCaves.Cave::id), b))
                                .executes(ctx -> com.mmmo.world.cave.CaveTricks.go(ctx.getSource().getPlayerOrException(), StringArgumentType.getString(ctx, "cave")) ? 1 : 0)))
                        .then(Commands.literal("room").then(Commands.argument("dungeon", StringArgumentType.word())   // ダンジョンの部屋の仕掛けの試し(波と扉は本物)
                                .then(Commands.argument("room", StringArgumentType.word())
                                        .executes(ctx -> com.mmmo.world.cave.DungeonTricks.go(ctx.getSource().getPlayerOrException(), StringArgumentType.getString(ctx, "dungeon"), StringArgumentType.getString(ctx, "room")) ? 1 : 0))))
                        .then(Commands.literal("win").executes(ctx -> com.mmmo.world.cave.CaveTricks.win(ctx.getSource().getPlayerOrException()) ? 1 : 0))
                        .then(Commands.literal("reset").executes(ctx -> {
                            com.mmmo.world.cave.CaveTricks.reset();
                            return 1;
                        })))
                .then(Commands.literal("desaria")
                        .then(Commands.literal("wish").then(Commands.argument("wish", StringArgumentType.word())
                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(java.util.Arrays.stream(com.mmmo.desaria.Wish.values()).map(com.mmmo.desaria.Wish::id), b))
                                .executes(ctx -> desaria(ctx.getSource(), com.mmmo.desaria.Desarias.chooseWish(ctx.getSource().getPlayerOrException(), StringArgumentType.getString(ctx, "wish"))))))
                        .then(Commands.literal("evolve").then(Commands.argument("index", IntegerArgumentType.integer(1, 5))
                                .executes(ctx -> desaria(ctx.getSource(), com.mmmo.desaria.Desarias.forced(() -> com.mmmo.desaria.Desarias.evolve(ctx.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(ctx, "index") - 1))))))
                        .then(Commands.literal("hatch").executes(ctx -> desaria(ctx.getSource(), com.mmmo.desaria.Desarias.forced(() -> com.mmmo.desaria.Desarias.hatch(ctx.getSource().getPlayerOrException())))))
                        .then(Commands.literal("form").then(Commands.argument("form", StringArgumentType.greedyString())
                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(java.util.Arrays.stream(com.mmmo.desaria.Form.values()).map(com.mmmo.desaria.Form::id), b))
                                .executes(ctx -> desaria(ctx.getSource(), com.mmmo.desaria.Desarias.forced(() -> com.mmmo.desaria.Desarias.chooseForm(ctx.getSource().getPlayerOrException(), StringArgumentType.getString(ctx, "form")))))))
                        // 確認用: デザリアの決まり破りを付け直す(<決まり破り> <きっかけ>)・Q のゲージを満たす(2026-11-19)
                        .then(Commands.literal("break")
                                .then(Commands.literal("charge").executes(ctx -> {
                                    com.mmmo.desaria.Breaks.setGauge(ctx.getSource().getPlayerOrException(), com.mmmo.desaria.Breaks.GAUGE_MAX);
                                    return 1;
                                }))
                                .then(Commands.argument("kind", StringArgumentType.word())
                                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(java.util.Arrays.stream(com.mmmo.desaria.Breaks.Kind.values()).map(k -> k.id), b))
                                        .then(Commands.argument("trigger", StringArgumentType.word())
                                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(com.mmmo.desaria.Breaks.TRIGGERS.keySet(), b))
                                                .executes(ctx -> {
                                                    com.mmmo.desaria.Breaks.Kind k = com.mmmo.desaria.Breaks.Kind.of(StringArgumentType.getString(ctx, "kind"));
                                                    String t = StringArgumentType.getString(ctx, "trigger");
                                                    if (k == null || !com.mmmo.desaria.Breaks.TRIGGERS.containsKey(t) || !com.mmmo.desaria.Desarias.get(ctx.getSource().getPlayerOrException()).hatched()) return 0;
                                                    com.mmmo.desaria.Breaks.give(ctx.getSource().getPlayerOrException(), k, t);
                                                    return 1;
                                                }))))
                        .then(Commands.literal("exp").then(Commands.argument("amount", IntegerArgumentType.integer(1)).executes(ctx -> {
                            com.mmmo.desaria.Desarias.onExp(ctx.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(ctx, "amount"));
                            com.mmmo.desaria.Desarias.sync(ctx.getSource().getPlayerOrException());
                            return desaria(ctx.getSource(), com.mmmo.desaria.Desarias.Result.OK);
                        })))
                        .then(Commands.literal("reset").executes(ctx -> {
                            com.mmmo.desaria.Desarias.reset(ctx.getSource().getPlayerOrException());
                            return desaria(ctx.getSource(), com.mmmo.desaria.Desarias.Result.OK);
                        })))
                // 確認用: 今いる場所の落とし物の表から、未鑑定の装備を 1 つ足元へ落とす(確率なし。依頼者の指示 2026-11-22)
                .then(Commands.literal("drop")
                        .executes(ctx -> drop(ctx.getSource(), -1, ""))
                        .then(Commands.argument("level", IntegerArgumentType.integer(1))
                                .executes(ctx -> drop(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "level"), ""))
                                .then(Commands.argument("rarity", StringArgumentType.word())
                                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(java.util.Arrays.stream(GearRarity.values()).filter(r -> r != GearRarity.NORMAL).map(GearRarity::getSerializedName), b))
                                        .executes(ctx -> drop(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "level"), StringArgumentType.getString(ctx, "rarity"))))))
                .then(Commands.literal("gear").then(Commands.argument("item", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(GEAR_ITEMS, b))
                        .then(Commands.argument("level", IntegerArgumentType.integer(1))
                                .executes(ctx -> gear(ctx.getSource(), StringArgumentType.getString(ctx, "item"), IntegerArgumentType.getInteger(ctx, "level"), "normal"))
                                .then(Commands.argument("rarity", StringArgumentType.word())
                                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(java.util.Arrays.stream(GearRarity.values()).map(GearRarity::getSerializedName), b))
                                        .executes(ctx -> gear(ctx.getSource(), StringArgumentType.getString(ctx, "item"), IntegerArgumentType.getInteger(ctx, "level"), StringArgumentType.getString(ctx, "rarity")))
                                        // 確認用: 未鑑定で渡す(鑑定の演出を見る。2026-11-17)
                                        .then(Commands.literal("unidentified").executes(ctx -> {
                                            UNIDENTIFIED_GEAR = true;
                                            try {
                                                return gear(ctx.getSource(), StringArgumentType.getString(ctx, "item"), IntegerArgumentType.getInteger(ctx, "level"), StringArgumentType.getString(ctx, "rarity"));
                                            } finally {
                                                UNIDENTIFIED_GEAR = false;
                                            }
                                        }))))))
                // 見た目の確認用: 目録を開く(メニューのボタンと同じ。2026-11-25)
                .then(Commands.literal("catalog").executes(ctx -> {
                    com.mmmo.world.Catalog.open(ctx.getSource().getPlayerOrException());
                    return 1;
                }))
                // 見た目の確認用: 敵の技のエフェクトと、予兆の赤いエリアを、向いている先に出す
                .then(Commands.literal("fx").then(Commands.argument("kind", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(java.util.Arrays.stream(com.mmmo.mob.fx.MobFx.Kind.values()).map(k -> k.name().toLowerCase(java.util.Locale.ROOT)), b))
                        .executes(ctx -> fx(ctx.getSource(), StringArgumentType.getString(ctx, "kind"), 4F))
                        .then(Commands.argument("size", com.mojang.brigadier.arguments.FloatArgumentType.floatArg(0.2F, 64F))
                                .executes(ctx -> fx(ctx.getSource(), StringArgumentType.getString(ctx, "kind"), com.mojang.brigadier.arguments.FloatArgumentType.getFloat(ctx, "size")))
                                // repeat = 4 tick おきに繰り返す回数(息のように出し続ける物の確認。2026-11-25)
                                .then(Commands.argument("repeat", IntegerArgumentType.integer(1, 40)).executes(ctx -> {
                                    var src = ctx.getSource();
                                    String kind = StringArgumentType.getString(ctx, "kind");
                                    float size = com.mojang.brigadier.arguments.FloatArgumentType.getFloat(ctx, "size");
                                    for (int i = 1; i < IntegerArgumentType.getInteger(ctx, "repeat"); i++) com.mmmo.core.Scheduler.later(src.getLevel(), i * 4, () -> fx(src, kind, size));
                                    return fx(src, kind, size);
                                })))))
                // 見た目の確認用: レイドのボスの登場演出を自分にだけ出す(一番近い生き物をボスとして寄せる。2026-11-24)
                // 確認用: 場所に関係なく、未鑑定の装備を n 個(種類はランダム・レア度はアンコモン〜ミシックから等しく・レベルは自分。持ち物へ。依頼者の指示 2026-11-24)
                .then(Commands.literal("randomgear")
                        .executes(ctx -> randomGear(ctx.getSource(), 1))
                        .then(Commands.argument("count", IntegerArgumentType.integer(1, 36)).executes(ctx -> randomGear(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "count")))))
                // 見た目の確認用: そのレア度の剣で鑑定の演出を出す(物は渡さない。2026-11-24)
                .then(Commands.literal("reveal").then(Commands.argument("rarity", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(java.util.Arrays.stream(GearRarity.values()).map(GearRarity::getSerializedName), b))
                        .executes(ctx -> {
                            var p = ctx.getSource().getPlayerOrException();
                            String name = StringArgumentType.getString(ctx, "rarity");
                            GearRarity r = java.util.Arrays.stream(GearRarity.values()).filter(x -> x.getSerializedName().equals(name)).findFirst().orElse(null);
                            if (r == null || r == GearRarity.NORMAL) return 0;
                            var stack = GearGen.create(Baseline.data(), com.mmmo.core.registry.ModItems.SWORD.get(), 20, r, p.getRandom());
                            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, new com.mmmo.economy.IdentifyRevealPayload(stack));
                            return 1;
                        })))
                // 確認用: その場所の鐘の横へ行って鐘を鳴らす(2026-11-25 レイドの専用の場)
                .then(Commands.literal("raid").then(Commands.argument("site", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(com.mmmo.world.Raids.SITES.stream().map(x -> x.id), b))
                        .executes(ctx -> {
                            var p = ctx.getSource().getPlayerOrException();
                            var s = com.mmmo.world.Raids.site(StringArgumentType.getString(ctx, "site"));
                            var w = p.server.getLevel(com.mmmo.world.ModDimensions.WORLD);
                            if (s == null || w == null) return 0;
                            var at = s.waitSpot();
                            p.teleportTo(w, at.x, at.y, at.z, p.getYRot(), 0F);
                            return com.mmmo.world.Raids.tryStart(w, s, p) ? 1 : 0;
                        })))
                // 確認用: 燃える前の都へ、出来事を選んで入る(all = くじの代わりに頭から 3 つ、boss = 主から。2026-12-24)
                .then(Commands.literal("memory").then(Commands.argument("scene", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(java.util.stream.Stream.concat(java.util.stream.Stream.of("all", "boss"), java.util.Arrays.stream(com.mmmo.world.Memory.Scene.values()).map(x -> x.name().toLowerCase(java.util.Locale.ROOT))), b))
                        .executes(ctx -> {
                            String s = StringArgumentType.getString(ctx, "scene");
                            java.util.List<com.mmmo.world.Memory.Scene> all = new java.util.ArrayList<>(java.util.List.of(com.mmmo.world.Memory.Scene.values()));
                            all.sort(java.util.Comparator.comparingInt(x -> x.name().equalsIgnoreCase(s) ? 0 : 1));
                            com.mmmo.world.Memory.enterForTest(ctx.getSource().getPlayerOrException(), java.util.List.copyOf(all.subList(0, com.mmmo.world.Memory.STEPS)), s.equals("boss"));
                            return 1;
                        })))
                // 確認用: その場所のレイドの場を建てて、南の上から見下ろす所へ行く(2026-11-25)
                .then(Commands.literal("raidarena").then(Commands.argument("site", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(com.mmmo.world.Raids.SITES.stream().map(x -> x.id), b))
                        .executes(ctx -> {
                            var p = ctx.getSource().getPlayerOrException();
                            var s = com.mmmo.world.Raids.site(StringArgumentType.getString(ctx, "site"));
                            var a = com.mmmo.world.Raids.arenaLevel(p.server);
                            if (s == null || a == null) return 0;
                            com.mmmo.world.RaidArenas.ensure(a, s.arena);
                            var c = s.center();
                            p.teleportTo(a, c.x, c.y + s.radius() * 0.7, c.z + s.radius() + 12, 180F, 32F);
                            return 1;
                        })))
                // 見た目の確認用: 壊せる氷の物(檻・星)をその場に出す(持ち主が居ないので 2 秒で消える。2026-11-25)
                // 見た目の確認用: プレイヤーの強化の演出を自分に出す(power・guard・haste・spirit は 10 秒のオーラつき。other は色だけの光。2026-11-25)
                .then(Commands.literal("buff").then(Commands.argument("look", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(new String[] {"power", "guard", "haste", "spirit", "other"}, b))
                        .executes(ctx -> {
                            var p = ctx.getSource().getPlayerOrException();
                            String name = StringArgumentType.getString(ctx, "look").toUpperCase(java.util.Locale.ROOT);
                            com.mmmo.combat.buff.BuffFx.Look look = java.util.Arrays.stream(com.mmmo.combat.buff.BuffFx.Look.values()).filter(l -> l.name().equals(name)).findFirst().orElse(null);
                            com.mmmo.combat.buff.BuffFx.show(p, look, 200, 0x9BE07A);
                            return 1;
                        })))
                .then(Commands.literal("iceprop").then(Commands.argument("kind", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(new String[] {"cage", "star", "rope", "chain"}, b))
                        .executes(ctx -> {
                            var src = ctx.getSource();
                            var e = com.mmmo.core.registry.ModEntityTypes.ICE_PROP.get().create(src.getLevel());
                            if (e == null) return 0;
                            boolean star = StringArgumentType.getString(ctx, "kind").equals("star");
                            if (StringArgumentType.getString(ctx, "kind").equals("rope")) {
                                // 綱: 自分と、一番近い生き物の間に張る
                                var p = src.getPlayerOrException();
                                var other = p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, p.getBoundingBox().inflate(40), x -> x != p)
                                        .stream().min(java.util.Comparator.comparingDouble(x -> x.distanceToSqr(p))).orElse(null);
                                if (other == null) return 0;
                                e.setup(com.mmmo.mob.prop.IceProp.ROPE, 100F, 0, java.util.UUID.randomUUID(), null);
                                e.setEnds(other, p);
                                e.moveTo((p.getX() + other.getX()) * 0.5, p.getY() + 0.6, (p.getZ() + other.getZ()) * 0.5, 0F, 0F);
                                return src.getLevel().addFreshEntity(e) ? 1 : 0;
                            }
                            if (StringArgumentType.getString(ctx, "kind").equals("chain")) {
                                // 星座の鎖: 向いている先に錨を刺し、自分をつなぐ(見た目だけ。引き戻しは無い)
                                var p = src.getPlayerOrException();
                                var at = ahead(src, 3.5);
                                e.setup(com.mmmo.mob.prop.IceProp.CHAIN, 100F, 0, java.util.UUID.randomUUID(), null);
                                e.setEnds(e, p);
                                e.moveTo(at.x, p.getY(), at.z, 0F, 0F);
                                return src.getLevel().addFreshEntity(e) ? 1 : 0;
                            }
                            e.setup(star ? com.mmmo.mob.prop.IceProp.STAR : com.mmmo.mob.prop.IceProp.CAGE, 100F, 0, java.util.UUID.randomUUID(), null);
                            e.moveTo(src.getPosition().x, src.getPosition().y + (star ? 1.6 : 0), src.getPosition().z, 0F, 0F);
                            return src.getLevel().addFreshEntity(e) ? 1 : 0;
                        })))
                .then(Commands.literal("raidintro").then(Commands.argument("site", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(com.mmmo.world.Raids.SITES.stream().map(x -> x.id), b))
                        .executes(ctx -> {
                            var p = ctx.getSource().getPlayerOrException();
                            var target = p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, p.getBoundingBox().inflate(32), e -> e != p)
                                    .stream().min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(p))).orElse(null);
                            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, new com.mmmo.world.RaidIntroPayload(target != null ? target.getId() : -1, StringArgumentType.getString(ctx, "site")));
                            return 1;
                        })))
                // 見た目の確認用: 灰に沈む王を倒した後の終わりの演出を、自分の前 12 ブロックに王が居る事にして流す(2026-12-09 地図へ引く所の確認)
                .then(Commands.literal("ending").executes(ctx -> {
                    var p = ctx.getSource().getPlayerOrException();
                    net.minecraft.world.phys.Vec3 at = p.position().add(p.getLookAngle().multiply(1, 0, 1).normalize().scale(12));
                    net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, new com.mmmo.world.AshEndingPayload(at.x, at.y, at.z, p.getYRot() + 180F));
                    return 1;
                }))
                // 見た目の確認用: 打撃の演出だけを、向いている先の一番近い生き物に出す(傷は与えない。色は 16 進。2026-11-24 ドット調の試し)
                .then(Commands.literal("hitfx").then(Commands.argument("grade", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(new String[] {"light", "heavy", "ultimate"}, b))
                        .then(Commands.argument("color", StringArgumentType.word()).executes(ctx -> {
                            var p = ctx.getSource().getPlayerOrException();
                            var grade = com.mmmo.combat.hit.HitGrade.valueOf(StringArgumentType.getString(ctx, "grade").toUpperCase(java.util.Locale.ROOT));
                            int color = Integer.parseInt(StringArgumentType.getString(ctx, "color"), 16);
                            var target = p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, p.getBoundingBox().inflate(6), e -> e != p)
                                    .stream().min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(p))).orElse(null);
                            if (target == null) return 0;
                            com.mmmo.combat.hit.HitFeel.play(p.serverLevel(), p, target, com.mmmo.combat.hit.HitFeel.hitPos(p, target), grade, color);
                            return 1;
                        }))))
                // 見た目の確認用: スキルのエフェクトだけを出す(傷は与えない。skill/fx/SkillFx)
                .then(Commands.literal("skillfx").then(Commands.argument("skill", StringArgumentType.word())
                        .executes(ctx -> {
                            var p = ctx.getSource().getPlayerOrException();
                            var def = com.mmmo.skill.SkillDefs.of(StringArgumentType.getString(ctx, "skill"));
                            if (def == null) return 0;
                            com.mmmo.skill.fx.SkillFx.play(p.serverLevel(), p, def);
                            return 1;
                        })))
                // 見た目の確認用: 見本帳の案を、前の一番近い敵(居なければ前 3 ブロック)に出す(2026-12-23)
                .then(Commands.literal("bookfx").then(Commands.argument("art", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(java.util.Arrays.stream(com.mmmo.skill.fx.BookFx.Art.values()).map(s -> s.name().toLowerCase(java.util.Locale.ROOT)), b))
                        .then(Commands.argument("color", StringArgumentType.word()).executes(ctx -> bookFx(ctx, false))
                                // 横から見る: 使った人を居ないことにし、見ている向きに対して左から右へ撃つ
                                .then(Commands.literal("side").executes(ctx -> bookFx(ctx, true))))))
                // 見た目の確認用: 防壁系のスキルの膜を自分に張る・被弾・割れ・噛む・返す・破れる(2026-12-08)
                .then(Commands.literal("ward").then(Commands.argument("style", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(java.util.Arrays.stream(com.mmmo.skill.fx.Wards.Style.values()).map(s -> s.name().toLowerCase(java.util.Locale.ROOT)), b))
                        .executes(ctx -> com.mmmo.skill.fx.Wards.debug(ctx.getSource().getPlayerOrException(), StringArgumentType.getString(ctx, "style"), "set"))
                        .then(Commands.argument("what", StringArgumentType.word())
                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(java.util.stream.Stream.of("set", "hit", "crack", "bite", "reflect", "fade", "break"), b))
                                .executes(ctx -> com.mmmo.skill.fx.Wards.debug(ctx.getSource().getPlayerOrException(), StringArgumentType.getString(ctx, "style"),
                                        StringArgumentType.getString(ctx, "what"))))))
                // 見た目の確認用: 精霊使いの精霊 4 種(火・水・風・地)を前に並べる(2026-11-24)
                .then(Commands.literal("spirits").executes(ctx -> {
                    var p = ctx.getSource().getPlayerOrException();
                    var els = new com.mmmo.combat.element.Element[] {com.mmmo.combat.element.Element.FIRE, com.mmmo.combat.element.Element.WATER,
                            com.mmmo.combat.element.Element.AIR, com.mmmo.combat.element.Element.EARTH};
                    net.minecraft.world.phys.Vec3 f = p.getLookAngle().multiply(1, 0, 1).normalize(), side = new net.minecraft.world.phys.Vec3(-f.z, 0, f.x);
                    for (int i = 0; i < els.length; i++) {
                        var s = com.mmmo.core.registry.ModEntityTypes.FLOATING_SUMMON.get().create(p.serverLevel());
                        if (s == null) continue;
                        net.minecraft.world.phys.Vec3 at = p.position().add(f.scale(4)).add(side.scale((i - 1.5) * 1.6));
                        s.moveTo(at.x, p.getY() + 0.6, at.z, p.getYRot() + 180F, 0F);
                        s.setup(p.getUUID(), 90 + i, com.mmmo.skill.summon.SummonKind.SPIRIT, els[i].color, com.mmmo.skill.summon.Summons.spiritItem(els[i]));
                        p.serverLevel().addFreshEntity(s);
                    }
                    return 1;
                }))
                // 見た目の確認用: 炎の演出(client/fx/Blaze)を前方 8 ブロックに delay tick 後に出す(2026-11-23)
                .then(Commands.literal("blast").then(Commands.argument("kind", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(java.util.List.of("explosion", "small", "soul", "meteor", "trail", "orb", "card"), b))
                        .executes(ctx -> blast(ctx.getSource(), StringArgumentType.getString(ctx, "kind"), 0))
                        .then(Commands.argument("delay", IntegerArgumentType.integer(0, 200))
                                .executes(ctx -> blast(ctx.getSource(), StringArgumentType.getString(ctx, "kind"), IntegerArgumentType.getInteger(ctx, "delay"))))))
                .then(Commands.literal("area").then(Commands.argument("shape", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(java.util.List.of("circle", "ring", "line", "fan"), b))
                        .executes(ctx -> area(ctx.getSource(), StringArgumentType.getString(ctx, "shape")))))
                // 確認用(画面の見た目): 店と会話をその場で開く
                // 確認用: 自分のクランを一番目の砦の持ち主にして、門の外へ移り、防衛戦を始める(2026-11-25)
                .then(Commands.literal("defense").executes(ctx -> {
                    ServerPlayer dp = ctx.getSource().getPlayerOrException();
                    com.mmmo.party.Clans clans = com.mmmo.party.Clans.get(dp.server);
                    if (clans.of(dp.getUUID()) == null) {
                        ctx.getSource().sendFailure(Component.translatable("mmmo.defense.result.no_clan"));
                        return 0;
                    }
                    com.mmmo.world.WorldLayout.Fort f = com.mmmo.world.WorldLayout.FORTS.get(0);
                    com.mmmo.world.Forts.get(dp.server).setOwner(f.id(), clans.of(dp.getUUID()).id(), 0);
                    net.minecraft.server.level.ServerLevel lv = dp.server.getLevel(com.mmmo.world.ModDimensions.WORLD);
                    var at = com.mmmo.world.FortDefense.path(f).get(1);
                    if (lv != null) dp.teleportTo(lv, at.x, at.y, at.z, 180F, 0F);
                    return com.mmmo.world.FortDefense.start(dp, f.id()) == com.mmmo.world.FortDefense.Result.OK ? 1 : 0;
                }))
                // 確認用: 一番目の砦(持ち主なしにする)へ自分のクランで攻城戦を始め、赤い線の外へ移り、傭兵の札を配る(2026-12-09。クランが無ければ作る)
                // fort <番号> = その砦で。defend = 自分のクランを持ち主にし、試しの攻め手のクランに攻めさせる(守る側の確かめ)
                .then(Commands.literal("siege").executes(ctx -> siegeTest(ctx.getSource().getPlayerOrException(), 0, false))
                        .then(Commands.literal("fort").then(Commands.argument("n", IntegerArgumentType.integer(0))
                                .executes(ctx -> siegeTest(ctx.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(ctx, "n"), false))))
                        .then(Commands.literal("defend").executes(ctx -> siegeTest(ctx.getSource().getPlayerOrException(), 0, true))
                                .then(Commands.argument("n", IntegerArgumentType.integer(0))
                                        .executes(ctx -> siegeTest(ctx.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(ctx, "n"), true))))
                        // 確認用: 攻め手の傭兵を今居る場所へ置く(defend の時。置ける線の決まりは見ない)
                        .then(Commands.literal("foe").then(Commands.argument("mob", StringArgumentType.word()).executes(ctx -> {
                            ServerPlayer sp = ctx.getSource().getPlayerOrException();
                            String mob = StringArgumentType.getString(ctx, "mob");
                            for (com.mmmo.world.Sieges.Siege s : com.mmmo.world.Sieges.active()) {
                                if (s.level != sp.level()) continue;
                                return com.mmmo.world.SiegeUnits.spawn(s, com.mmmo.world.SiegeUnits.Side.ATTACK, SIEGE_FOE, "試しの攻め手", mob, sp.position(), sp.getYRot()) != null ? 1 : 0;
                            }
                            return 0;
                        })))
                        // 確認用: その敵を、今居る場所へ傭兵として置く(札と同じ決まり。2026-12-09)
                        .then(Commands.argument("mob", StringArgumentType.word()).executes(ctx -> {
                            ServerPlayer sp = ctx.getSource().getPlayerOrException();
                            String mob = StringArgumentType.getString(ctx, "mob");
                            com.mmmo.world.SiegeUnits.record(sp, mob);
                            return com.mmmo.world.SiegeUnits.place(sp, mob, sp.blockPosition()) == com.mmmo.world.SiegeUnits.Result.OK ? 1 : 0;
                        })))
                // 確認用: 称号を手に入れる(all = 全部。2026-11-25)
                .then(Commands.literal("title").then(Commands.argument("id", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(java.util.stream.Stream.concat(java.util.stream.Stream.of("all"), com.mmmo.title.Titles.ALL.keySet().stream()), b))
                        .executes(ctx -> {
                            ServerPlayer tp = ctx.getSource().getPlayerOrException();
                            String id = StringArgumentType.getString(ctx, "id");
                            if (id.equals("all")) com.mmmo.title.Titles.ALL.keySet().forEach(t -> com.mmmo.title.Titles.earn(tp, t));
                            else if (com.mmmo.title.Titles.ALL.containsKey(id)) com.mmmo.title.Titles.earn(tp, id);
                            else return 0;
                            return 1;
                        })))
                .then(Commands.literal("bank").executes(ctx -> {
                    com.mmmo.economy.Bank.open(ctx.getSource().getPlayerOrException());
                    return 1;
                }))
                .then(Commands.literal("shop").then(Commands.argument("shop", StringArgumentType.word())
                        .executes(ctx -> com.mmmo.economy.Shops.open(ctx.getSource().getPlayerOrException(), StringArgumentType.getString(ctx, "shop")) ? 1 : 0)))
                // 確認用: 魔物の図録を開く(elda・calm)
                .then(Commands.literal("bestiary").then(Commands.argument("region", StringArgumentType.word())
                        .executes(ctx -> com.mmmo.world.Bestiary.open(ctx.getSource().getPlayerOrException(), StringArgumentType.getString(ctx, "region")) ? 1 : 0)))
                // 確認用: 釣りの記録を開く
                .then(Commands.literal("fishlog").executes(ctx -> com.mmmo.fishing.Fishing.openLog(ctx.getSource().getPlayerOrException()) ? 1 : 0))
                .then(Commands.literal("talk").then(Commands.argument("npc", StringArgumentType.word())
                        .executes(ctx -> com.mmmo.npc.DialogueRunner.start(ctx.getSource().getPlayerOrException(), StringArgumentType.getString(ctx, "npc"), null) ? 1 : 0)))
                // 確認用: パッシブ(learn・equip・unequip・clear・list・info・count・state)と、体力・マナ・待ち時間・必殺のゲージ(2026-11-16)
                .then(com.mmmo.passive.PassiveCommands.passive())
                .then(com.mmmo.passive.PassiveCommands.hp())
                .then(com.mmmo.passive.PassiveCommands.mana())
                .then(com.mmmo.passive.PassiveCommands.cooldown())
                .then(com.mmmo.passive.PassiveCommands.gauge())
                // 確認用: 依頼を受ける・終える(道しるべの確認。2026-11-16)
                .then(Commands.literal("quest")
                        .then(Commands.literal("accept").then(Commands.argument("id", StringArgumentType.word())
                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(com.mmmo.quest.QuestDefs.LOADER.all().keySet().stream().map(net.minecraft.resources.ResourceLocation::getPath), b))
                                .executes(ctx -> com.mmmo.quest.QuestRunner.accept(ctx.getSource().getPlayerOrException(), StringArgumentType.getString(ctx, "id"), true) ? 1 : 0)))
                        .then(Commands.literal("complete").then(Commands.argument("id", StringArgumentType.word())
                                .executes(ctx -> com.mmmo.quest.QuestRunner.complete(ctx.getSource().getPlayerOrException(), StringArgumentType.getString(ctx, "id"), true) ? 1 : 0))))
                // 確認用: その場で生産盤を開く(生産台の代わりに自分の足元を台にする)
                .then(Commands.literal("craft").then(Commands.argument("line", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(java.util.Arrays.stream(com.mmmo.craft.CraftLine.values()).map(com.mmmo.craft.CraftLine::id), b))
                        .executes(ctx -> {
                            com.mmmo.craft.CraftLine line = com.mmmo.craft.CraftLine.byId(StringArgumentType.getString(ctx, "line"));
                            if (line == null) return 0;
                            net.minecraft.server.level.ServerPlayer p = ctx.getSource().getPlayerOrException();
                            com.mmmo.craft.Crafting.open(p, line, p.blockPosition());
                            return 1;
                        })))
                // 仲間の枠の確かめ用(模擬の仲間を n 人、組に入れる。体力はばらばら。1 人は戦闘不能の残りの秒あり)
                .then(Commands.literal("party_test").then(Commands.argument("count", IntegerArgumentType.integer(1, 5)).executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    int n = IntegerArgumentType.getInteger(ctx, "count");
                    String[] names = {"Alice_Long_Name", "Bob", "Chiharu", "Dmitri", "Eve"};
                    for (int i = 0; i < n; i++) {
                        ServerPlayer f = net.neoforged.neoforge.common.util.FakePlayerFactory.get(p.serverLevel(),
                                new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes(("mmmo-party-" + i).getBytes()), names[i]));
                        f.moveTo(p.getX() + 2 + i, p.getY(), p.getZ());
                        f.setHealth(f.getMaxHealth() * (0.2F + 0.2F * i));
                        com.mmmo.party.Parties.TEST_PLAYERS.put(f.getUUID(), f);
                        long now = p.serverLevel().getGameTime();
                        com.mmmo.party.Parties.BOOK.invite(p.getUUID(), f.getUUID(), now);
                        com.mmmo.party.Parties.BOOK.accept(f.getUUID(), p.getUUID(), now);
                    }
                    com.mmmo.party.Parties.sync(p.server, com.mmmo.party.Parties.BOOK.members(p.getUUID()));
                    return n;
                })))
                // 交易場の画面の確かめ(仮の売り手の出品を 3 件置いて、交易場を開く)
                .then(Commands.literal("market_test").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    ServerPlayer f = net.neoforged.neoforge.common.util.FakePlayerFactory.get(p.serverLevel(),
                            new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes("mmmo-market-test".getBytes()), "Merchant_Alice"));
                    net.minecraft.world.item.Item[] items = {com.mmmo.core.registry.ModItems.IRON_ORE.get(), com.mmmo.core.registry.ModItems.CRAFTED.get("elda_sword").get(), com.mmmo.core.registry.ModItems.WOLF_FANG.get()};
                    for (int i = 0; i < items.length; i++) {
                        f.getInventory().setItem(0, new net.minecraft.world.item.ItemStack(items[i], i == 1 ? 1 : 12));
                        com.mmmo.economy.market.Market.list(f, 0, 40L * (i + 1) * (i + 1));
                    }
                    com.mmmo.economy.market.Market.open(p);
                    return 1;
                }))
                // 取引の画面の確かめ(仮の相手と取引を始める。相手は鉄鉱石と 50 ヴェルを出して確定している)
                .then(Commands.literal("trade_test").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    ServerPlayer f = net.neoforged.neoforge.common.util.FakePlayerFactory.get(p.serverLevel(),
                            new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes("mmmo-trade-test".getBytes()), "Trader_Bob"));
                    f.moveTo(p.getX() + 1, p.getY(), p.getZ());
                    com.mmmo.economy.Money.add(f, 100);
                    com.mmmo.economy.trade.Trade.Session s = com.mmmo.economy.trade.Trade.begin(p, f);
                    s.of(f).offer.setItem(0, new net.minecraft.world.item.ItemStack(com.mmmo.core.registry.ModItems.IRON_ORE.get(), 8));
                    com.mmmo.economy.trade.Trade.setMoney(f, 50);
                    com.mmmo.economy.trade.Trade.toggleReady(f);
                    return 1;
                }))
                .then(Commands.literal("status").executes(ctx -> status(ctx.getSource(), ctx.getSource().getPlayerOrException()))));
    }

    /** /mmmo gear で出せる基礎アイテム(mmmo: の後ろ)。 */
    /** 確認用の gear … unidentified の間だけ立てる。 */
    private static boolean UNIDENTIFIED_GEAR;
    /** 移ってから灰に沈む王を呼ぶまで(tick。区画が読み込まれるのを待つ)。 */
    private static final int ASHKING_WAIT = 40;

    /** 灰に沈む王と戦う(依頼者 2026-12-07「灰の王の戦闘できるコマンド作成して」)。玉座の祭壇の印へ移り、少し待って王を呼ぶ(封印・昼夜は見ない)。 */
    /** 確認用の攻城戦の攻め手(サーバーに居ない人。defend の時のクランの長)。 */
    private static final java.util.UUID SIEGE_FOE = java.util.UUID.nameUUIDFromBytes("mmmo-siege-foe".getBytes(java.nio.charset.StandardCharsets.UTF_8));

    /** 確認用の攻城戦(/mmmo siege)。n = 砦の番号、defend = 自分のクランが守る側。 */
    private static int siegeTest(ServerPlayer sp, int n, boolean defend) {
        com.mmmo.party.Clans clans = com.mmmo.party.Clans.get(sp.server);
        if (clans.of(sp.getUUID()) == null) clans.create(sp.getUUID(), sp.getGameProfile().getName(), "試しのクラン", System.currentTimeMillis());
        com.mmmo.party.Clans.sync(sp.server, java.util.List.of(sp.getUUID()));
        com.mmmo.party.Clans.Clan mine = clans.of(sp.getUUID());
        if (mine == null || n >= com.mmmo.world.WorldLayout.FORTS.size()) {
            sp.sendSystemMessage(Component.translatable("mmmo.siege.result.no_clan"));
            return 0;
        }
        com.mmmo.world.WorldLayout.Fort f = com.mmmo.world.WorldLayout.FORTS.get(n);
        com.mmmo.world.Forts forts = com.mmmo.world.Forts.get(sp.server);
        net.minecraft.server.level.ServerLevel lv = sp.server.getLevel(com.mmmo.world.ModDimensions.WORLD);
        if (lv == null) return 0;
        forts.release(f.id());
        forts.find(sp.getUUID(), f.id());
        com.mmmo.world.Sieges.Siege old = com.mmmo.world.Sieges.at(f.id());
        if (old != null) com.mmmo.world.Sieges.end(sp.server, old, false);
        if (defend) {   // 自分のクランを持ち主にし、試しの攻め手(サーバーに居ない人のクラン)に攻めさせる。中庭へ移る
            if (clans.of(SIEGE_FOE) == null) clans.create(SIEGE_FOE, "siege_foe", "試しの攻め手", System.currentTimeMillis());
            forts.setOwner(f.id(), mine.id(), 0);
            net.minecraft.core.BlockPos home = com.mmmo.world.Forts.homePos(f);
            sp.teleportTo(lv, home.getX() + 0.5, home.getY(), home.getZ() + 0.5, com.mmmo.world.FortLayout.world(f, net.minecraft.core.Direction.NORTH).toYRot(), 0F);
            com.mmmo.world.Sieges.start(sp.server, lv, f.id(), clans.of(SIEGE_FOE).id(), mine.id());
        } else {
            int[] w = com.mmmo.world.FortLayout.world(f, 0, -(com.mmmo.world.Sieges.DEPLOY_R + 4));
            sp.teleportTo(lv, w[0] + 0.5, f.y() + 1, w[1] + 0.5, com.mmmo.world.FortLayout.world(f, net.minecraft.core.Direction.SOUTH).toYRot(), 0F);
            com.mmmo.world.Sieges.start(sp.server, lv, f.id(), mine.id(), null);
        }
        // 役割ごとに 1 種(兵・盾・槌・梯・投・錘・砲・坑・楽。2026-12-09)
        for (String mob : java.util.List.of("plains_wolf", "goblin", "horned_boar", "thorn_spider", "scarecrow", "ice_ape", "wisp", "sand_swimmer", "orchestra_horn")) {
            com.mmmo.world.SiegeUnits.record(sp, mob);
            for (int k = 0; k < 2; k++) com.mmmo.house.Mail.give(sp, com.mmmo.world.UnitSealItem.of(mob));
        }
        com.mmmo.world.Sieges.syncAll(sp.server);
        return 1;
    }

    private static int ashKing(ServerPlayer p) {
        var level = p.server.getLevel(com.mmmo.world.ModDimensions.WORLD);
        if (level == null) return 0;
        // 灰に沈む王はレイド(2026-12-08): 玉座の鐘の横へ行き、封印を見ずにレイドを始める(近くの人も一緒に灰の場へ)
        var s = com.mmmo.world.Raids.ASH_THRONE;
        var at = s.waitSpot();
        p.teleportTo(level, at.x, at.y, at.z, p.getYRot(), 0F);
        com.mmmo.core.Scheduler.later(level, ASHKING_WAIT, () -> {
            if (!p.isAlive() || p.level() != level) return;
            if (!com.mmmo.world.Raids.tryStart(level, s, p, true)) p.sendSystemMessage(Component.translatable("mmmo.cmd.ashking.failed"));
        });
        return 1;
    }

    private static final java.util.List<String> GEAR_ITEMS = java.util.List.of("sword", "staff", "spear", "dagger", "bow", "helm", "armor", "greaves", "boots", "ring", "necklace", "bracelet");

    /** 確認用: 未鑑定の装備を count 個、持ち物へ(入らなければ足元)。 */
    public static int randomGear(CommandSourceStack source, int count) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        int level = com.mmmo.playerclass.Progression.get(player).level();
        java.util.List<GearRarity> rarities = java.util.Arrays.stream(GearRarity.values()).filter(r -> r != GearRarity.NORMAL).toList();
        for (int i = 0; i < count; i++) {
            net.minecraft.world.item.Item item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(Mmmo.id(GEAR_ITEMS.get(player.getRandom().nextInt(GEAR_ITEMS.size()))));
            GearRarity rarity = rarities.get(player.getRandom().nextInt(rarities.size()));
            net.minecraft.world.item.ItemStack stack = com.mmmo.loot.Gear.markUnidentified(GearGen.create(Baseline.data(), item, level, rarity, player.getRandom()));
            if (!player.getInventory().add(stack)) player.drop(stack, false);
        }
        source.sendSuccess(() -> Component.translatable("commands.mmmo.randomgear", count, level), false);
        return count;
    }

    /** 確認用: 装備を 1つ渡す(ノーマルは個体差なし、他は乱数)。 */
    /**
     * 確認用: 今いる場所の落とし物の表(DropTable.at)から 1 つ作り、未鑑定で足元へ落とす(本人だけ拾える)。敵の落とし物と同じ作り方で、確率だけを飛ばす。
     * level が負なら自分のレベル。rarity が空なら、基準表の重みでアンコモン以上から選ぶ(ノーマルは未鑑定にならないので選ばない。私の判断)。
     */
    private static int drop(CommandSourceStack source, int level, String rarityName) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        var d = Baseline.data();
        var rnd = player.getRandom();
        com.mmmo.loot.DropTable table = com.mmmo.loot.DropTable.at(player.getX(), player.getY(), player.getZ());
        if (table == null) {
            source.sendFailure(Component.translatable("commands.mmmo.drop.no_table"));
            return 0;
        }
        GearRarity rarity;
        if (rarityName.isEmpty()) {
            rarity = GearGen.rollRarity(d, rnd);
            for (int i = 0; i < 64 && rarity == GearRarity.NORMAL; i++) rarity = GearGen.rollRarity(d, rnd);
        } else {
            rarity = java.util.Arrays.stream(GearRarity.values()).filter(r -> r.getSerializedName().equals(rarityName)).findFirst().orElse(null);
        }
        if (rarity == null || rarity == GearRarity.NORMAL) {
            source.sendFailure(Component.translatable("commands.mmmo.drop.rarity"));
            return 0;
        }
        com.mmmo.loot.DropTable.Entry e = GearGen.pickEntry(table, Progression.get(player).classId(), rarity, rnd);
        if (e == null || e.rarity() == GearRarity.NORMAL) {
            source.sendFailure(Component.translatable("commands.mmmo.drop.no_table"));
            return 0;
        }
        int lv = Baseline.clampLevel(d, level < 0 ? Progression.get(player).level() : level);
        net.minecraft.world.item.ItemStack out = GearGen.createFixed(d, GearGen.complete(d, table, e), lv, rnd);
        com.mmmo.loot.GearLooks.mark(out, com.mmmo.loot.DropTable.idOf(table));
        out = com.mmmo.combat.element.Elements.onDrop(com.mmmo.loot.Gear.markUnidentified(out), player.getX(), player.getZ(), true, rnd);
        net.minecraft.world.entity.item.ItemEntity item = new net.minecraft.world.entity.item.ItemEntity(player.level(), player.getX(), player.getY() + 0.5, player.getZ(), out);
        item.setDefaultPickUpDelay();
        player.level().addFreshEntity(item);
        com.mmmo.loot.OwnDrops.mark(item, player);   // 本人だけ拾える + 本人の画面で光る(2026-11-24: 前は光の合図を送っていなかった)
        String place = com.mmmo.loot.DropTable.idOf(table);
        source.sendSuccess(() -> Component.translatable("commands.mmmo.drop", place, lv), false);
        return 1;
    }

    private static int gear(CommandSourceStack source, String itemName, int level, String rarityName) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        GearRarity rarity = java.util.Arrays.stream(GearRarity.values()).filter(r -> r.getSerializedName().equals(rarityName)).findFirst().orElse(null);
        if (rarity == null || !GEAR_ITEMS.contains(itemName)) {
            source.sendFailure(Component.translatable("commands.mmmo.gear.failed"));
            return 0;
        }
        net.minecraft.world.item.Item item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(Mmmo.id(itemName));
        net.minecraft.world.item.ItemStack stack = rarity == GearRarity.NORMAL ? GearGen.plain(item, Baseline.clampLevel(Baseline.data(), level))
                : GearGen.create(Baseline.data(), item, level, rarity, player.getRandom());
        if (UNIDENTIFIED_GEAR) com.mmmo.loot.Gear.markUnidentified(stack);
        Component name = stack.getHoverName();   // 持ち物へ入れると stack は空になるので、名前は先に取る(2026-11-25: 前は「空気」と出ていた)
        if (!player.getInventory().add(stack)) player.drop(stack, false);
        source.sendSuccess(() -> Component.translatable("commands.mmmo.gear", name, level), false);
        return 1;
    }

    /** 確認用: 向いている先(水平に FX_AHEAD ブロック)。 */
    public static final double FX_AHEAD = 7.0;
    /** 確認用の予兆の長さ(tick)とエフェクトの色。 */
    public static final int AREA_TICKS = 40, FX_COLOR = 0xB8E06A;

    private static net.minecraft.world.phys.Vec3 ahead(CommandSourceStack source, double d) {
        return source.getPosition().add(net.minecraft.world.phys.Vec3.directionFromRotation(0F, source.getRotation().y).scale(d));
    }

    /** 見た目の確認用: 炎の演出を前方に出す(傷は与えない。orb だけは本物の爆裂の弾を撃つ)。 */
    private static int blast(CommandSourceStack src, String kind, int delay) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var p = src.getPlayerOrException();
        var level = p.serverLevel();
        net.minecraft.world.phys.Vec3 look = net.minecraft.world.phys.Vec3.directionFromRotation(0F, p.getYRot());
        net.minecraft.world.phys.Vec3 at = p.position().add(look.scale(8));
        Runnable run = switch (kind) {
            case "explosion" -> () -> com.mmmo.skill.fx.SkillFx.send(level, com.mmmo.skill.fx.SkillFx.Kind.EXPLOSION, at, 0F, 3.5F, 360, 0xFF9A3A, true, p);
            case "small" -> () -> com.mmmo.skill.fx.SkillFx.send(level, com.mmmo.skill.fx.SkillFx.Kind.EXPLOSION, at, 0F, 2F, 360, 0xFF7A3A, false, p);
            case "soul" -> () -> com.mmmo.skill.fx.SkillFx.send(level, com.mmmo.skill.fx.SkillFx.Kind.EXPLOSION, at, 0F, 3F, 360, 0x8CE0C8, false, p);
            case "meteor" -> () -> {
                com.mmmo.skill.fx.SkillFx.send(level, com.mmmo.skill.fx.SkillFx.Kind.METEOR, at, 0F, 4F, 30, 0xFF6A2A, true, p);
                com.mmmo.core.Scheduler.later(level, 30, () -> com.mmmo.skill.fx.SkillFx.send(level, com.mmmo.skill.fx.SkillFx.Kind.EXPLOSION, at, 0F, 4F, 360, 0xFF6A2A, true, p));
            };
            case "trail" -> () -> com.mmmo.skill.fx.SkillFx.send(level, com.mmmo.skill.fx.SkillFx.Kind.FIRE_TRAIL, p.position(), p.getYRot(), 8F, 0, 0xFF6A2A, false, p);
            case "orb" -> () -> com.mmmo.skill.RareSkills.cast(level, p, com.mmmo.skill.SkillDefs.of("burst_orb"), com.mmmo.combat.hit.HitGrade.HEAVY);
            case "card" -> () -> com.mmmo.skill.SkillEffects.apply(p, com.mmmo.skill.SkillDefs.of("ace_card"), com.mmmo.combat.hit.HitGrade.HEAVY);
            default -> null;
        };
        if (run == null) return 0;
        if (delay > 0) com.mmmo.core.Scheduler.later(level, delay, run);
        else run.run();
        return 1;
    }

    private static int fx(CommandSourceStack source, String kind, float size) {
        com.mmmo.mob.fx.MobFx.Kind k;
        try {
            k = com.mmmo.mob.fx.MobFx.Kind.valueOf(kind.toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            source.sendFailure(Component.translatable("commands.mmmo.fx.unknown", kind));
            return 0;
        }
        // 体の周りに出る物(溜めの合図・炎・星)は、腰の高さに出す
        boolean body0 = k == com.mmmo.mob.fx.MobFx.Kind.SIGN || k == com.mmmo.mob.fx.MobFx.Kind.DANGER || k == com.mmmo.mob.fx.MobFx.Kind.GATHER
                || k == com.mmmo.mob.fx.MobFx.Kind.FLAME || k == com.mmmo.mob.fx.MobFx.Kind.STARS;
        boolean body = body0;
        if (k == com.mmmo.mob.fx.MobFx.Kind.ICE_SHATTER || k == com.mmmo.mob.fx.MobFx.Kind.WISH_HIT || k == com.mmmo.mob.fx.MobFx.Kind.BOSS_RELEASE) body = true;
        // 氷の溜めと星の誕生は、向きの所に長さ(tick)を入れる
        float yaw0 = k == com.mmmo.mob.fx.MobFx.Kind.ICE_GATHER || k == com.mmmo.mob.fx.MobFx.Kind.STAR_FORM || k == com.mmmo.mob.fx.MobFx.Kind.FIRE_GATHER ? 40F : k == com.mmmo.mob.fx.MobFx.Kind.VORTEX || k == com.mmmo.mob.fx.MobFx.Kind.STEPWELL ? 120F : k == com.mmmo.mob.fx.MobFx.Kind.SEAL_TOWER ? 100F
                : k == com.mmmo.mob.fx.MobFx.Kind.FLAME_SEA ? 0F
                : k == com.mmmo.mob.fx.MobFx.Kind.WIND_STORM ? 30F : k == com.mmmo.mob.fx.MobFx.Kind.ROCKFALL || k == com.mmmo.mob.fx.MobFx.Kind.PETAL_RAIN || k == com.mmmo.mob.fx.MobFx.Kind.SWORD_RAIN ? 20F
                : k == com.mmmo.mob.fx.MobFx.Kind.MAGIC_CIRCLE || k == com.mmmo.mob.fx.MobFx.Kind.SAND_VORTEX ? 60F : k == com.mmmo.mob.fx.MobFx.Kind.MOONLIGHT ? 2F
                : k == com.mmmo.mob.fx.MobFx.Kind.BOSS_TELL ? -40F      // ボスの飾り(2026-11-29): 構えはパリィできない大技の形で見る、技の出は大技の形で見る
                : k == com.mmmo.mob.fx.MobFx.Kind.BOSS_RELEASE ? source.getRotation().y + com.mmmo.mob.fx.MobFx.BIG : source.getRotation().y;
        float yaw = yaw0;
        int color = k.name().startsWith("ICE_") || k.name().startsWith("FROST_") || k == com.mmmo.mob.fx.MobFx.Kind.STAR_FORM || k == com.mmmo.mob.fx.MobFx.Kind.WHITEOUT ? 0x8CE6FF : FX_COLOR;
        // 仮面の大梟の大技(2026-11-25): 目は溜め 30、降る羽根は 60 tick、羽根の壁は隙間 3 つ(色の所に詰める)。場の全体に出る物は自分の足元を真ん中にする
        if (k == com.mmmo.mob.fx.MobFx.Kind.WISH_HIT) color = (int) (source.getLevel().getGameTime() / 60 % 8);      // 願いの一撃は、3 秒ごとに次の願い(8 種を順に。繰り返しの間は同じ願い)
        if (k == com.mmmo.mob.fx.MobFx.Kind.EYES_WATCH) yaw = 30F;
        else if (k == com.mmmo.mob.fx.MobFx.Kind.STAR_SKY) yaw = 100F;
        else if (k == com.mmmo.mob.fx.MobFx.Kind.FEATHER_FALL || k == com.mmmo.mob.fx.MobFx.Kind.FEATHER_STILL) yaw = 60F;
        if (k == com.mmmo.mob.fx.MobFx.Kind.FEATHER_WALL) color = com.mmmo.mob.fx.MobFx.packGaps(new double[] {-size * 0.6, size * 0.05, size * 0.55});
        if (k == com.mmmo.mob.fx.MobFx.Kind.EYES_WATCH || k == com.mmmo.mob.fx.MobFx.Kind.EYES_SHUT || k == com.mmmo.mob.fx.MobFx.Kind.FEATHER_WALL
                || k == com.mmmo.mob.fx.MobFx.Kind.FEATHER_FALL || k == com.mmmo.mob.fx.MobFx.Kind.FEATHER_STILL
                || k == com.mmmo.mob.fx.MobFx.Kind.STAR_SKY || k == com.mmmo.mob.fx.MobFx.Kind.SKY_CLEAR) {
            com.mmmo.mob.fx.MobFx.playFar(source.getLevel(), k, source.getPosition(), yaw, size, color);
            return 1;
        }
        com.mmmo.mob.fx.MobFx.play(source.getLevel(), k, ahead(source, FX_AHEAD).add(0, body ? 1.2 : 0, 0), yaw, size, color);
        return 1;
    }

    private static int area(CommandSourceStack source, String shape) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        float yaw = source.getRotation().y;
        com.mmmo.mob.fx.Area a = switch (shape) {
            case "ring" -> com.mmmo.mob.fx.Area.ring(ahead(source, FX_AHEAD + 6), 4.5, 11);
            case "line" -> com.mmmo.mob.fx.Area.line(ahead(source, 2), yaw, 16, 2.0);
            case "fan" -> com.mmmo.mob.fx.Area.fan(ahead(source, 2), yaw, 7, 60);
            default -> com.mmmo.mob.fx.Area.circle(ahead(source, FX_AHEAD), 4);
        };
        com.mmmo.mob.fx.Telegraphs.show(player, a, AREA_TICKS);
        return 1;
    }

    private static int stats(CommandSourceStack source, ServerPlayer player) {
        PlayerRpg r = Progression.get(player);
        source.sendSuccess(() -> Component.translatable("commands.mmmo.stat", r.stats().toString(), Progression.unspent(Baseline.data(), r)), false);
        return 1;
    }

    private static int status(CommandSourceStack source, ServerPlayer player) {
        PlayerRpg r = Progression.get(player);
        source.sendSuccess(() -> Component.translatable("commands.mmmo.status", Component.translatable(ClassDef.nameKey(r.classId())), r.level(), r.exp(), Baseline.expToNext(r.level())), false);
        return r.level();
    }

    /** デザリアの確認用のコマンドの結果を出す。 */
    private static int desaria(CommandSourceStack source, com.mmmo.desaria.Desarias.Result r) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        if (r != com.mmmo.desaria.Desarias.Result.OK) {
            source.sendFailure(Component.translatable("commands.mmmo.desaria." + r.name().toLowerCase(java.util.Locale.ROOT)));
            return 0;
        }
        com.mmmo.desaria.DesariaData data = com.mmmo.desaria.Desarias.get(source.getPlayerOrException());
        source.sendSuccess(() -> Component.translatable("commands.mmmo.desaria.info", data.wish(), data.tier(), data.exp()), false);
        return 1;
    }

    /** 見た目の確認用: 見本帳の案 1 つを、前の一番近い敵(居なければ前 3 ブロック)に出す。 */
    private static int bookFx(com.mojang.brigadier.context.CommandContext<CommandSourceStack> ctx, boolean side) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var p = ctx.getSource().getPlayerOrException();
        var art = com.mmmo.skill.fx.BookFx.Art.valueOf(StringArgumentType.getString(ctx, "art").toUpperCase(java.util.Locale.ROOT));
        var look = net.minecraft.world.phys.Vec3.directionFromRotation(0, p.getYRot());
        var t = p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(8)).stream().min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(p))).orElse(null);
        com.mmmo.skill.fx.SkillFx.send(p.serverLevel(), com.mmmo.skill.fx.SkillFx.Kind.MIX, t == null ? p.position().add(look.scale(3)) : t.position(), p.getYRot() + (side ? 70F : 0F), t == null ? 1F : com.mmmo.skill.fx.BookFx.scaleOf(t),
                com.mmmo.skill.fx.BookFx.BASE + art.ordinal(), Integer.parseInt(StringArgumentType.getString(ctx, "color"), 16), false, side ? null : p);
        return 1;
    }
}
