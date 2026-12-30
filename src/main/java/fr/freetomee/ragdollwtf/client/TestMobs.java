package fr.freetomee.ragdollwtf.client;

import fr.freetomee.ragdollwtf.MobsRagdoll;
import fr.freetomee.ragdollwtf.RagdollWtf;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;

import java.util.ArrayList;
import java.util.List;

/** Suite du test automatique : fait tomber tous les mobs du jeu, puis laisse un troupeau se balader dans l'herbe. */
final class TestMobs {
    private static final int PAR_LOT = 12;
    private static final List<EntityType<?>> TYPES = new ArrayList<>();
    private static final List<Mob> LOT = new ArrayList<>();
    private static int t, lot, prairie = -1, chutesAvant;

    private TestMobs() {
    }

    private static void commandes(MinecraftServer srv, String... cs) {
        for (String c : cs) srv.getCommands().performPrefixedCommand(srv.createCommandSourceStack().withSuppressedOutput(), c);
    }

    private static void photo(Minecraft mc, String nom) {
        Screenshot.grab(mc.gameDirectory, nom, mc.getMainRenderTarget(), 1, m -> {
        });
    }

    /** @return vrai quand c'est fini */
    static boolean tick(Minecraft mc) {
        MinecraftServer srv = mc.getSingleplayerServer();
        if (srv == null || mc.player == null) return false;
        if (prairie >= 0) return prairie(mc, srv);
        if (t == 0) {
            if (lot == 0) srv.execute(() -> {
                commandes(srv, "difficulty easy", "gamemode spectator @a", "fill -20 100 -20 40 100 20 minecraft:grass_block", "fill -20 101 -20 40 108 20 minecraft:air", "fill -20 109 -20 40 116 20 minecraft:air");
                for (EntityType<?> ty : BuiltInRegistries.ENTITY_TYPE)
                    if (ty.create(srv.overworld(), EntitySpawnReason.COMMAND) instanceof Mob m && !(m instanceof EnderDragon)) TYPES.add(ty);
                // un premier lot en gros plan
                int n = 0;
                for (String nom : new String[]{"cow", "slime", "elder_guardian", "chicken", "zombie", "spider", "sheep", "horse", "creeper", "iron_golem", "wolf", "villager"}) {
                    for (EntityType<?> ty : BuiltInRegistries.ENTITY_TYPE) if (EntityType.getKey(ty).getPath().equals(nom)) TYPES.add(n++, ty);
                }
                RagdollWtf.LOGGER.info("AUTOTEST mobs : " + TYPES.size() + " types");
            });
            mc.options.hideGui = true;
        }
        if (t == (lot == 0 ? 60 : 5)) {
            int n = lot;
            srv.execute(() -> {
                commandes(srv, "kill @e[type=!player]", n == 0 ? "tp @a -5 106.5 0 -90 38" : "tp @a -9 109 0 -90 32");
                ServerLevel l = srv.overworld();
                LOT.clear();
                for (int i = 0; i < PAR_LOT && n * PAR_LOT + i < TYPES.size(); i++) {
                    if (!(TYPES.get(n * PAR_LOT + i).create(l, EntitySpawnReason.COMMAND) instanceof Mob m)) continue;
                    m.snapTo(-1 + (i / 4) * (n == 0 ? 3.2 : 5), 101, (n == 0 ? -5 : -8) + (i % 4) * (n == 0 ? 3 : 4.5), 0, 0);
                    m.yBodyRot = m.yHeadRot = 0;
                    m.setPersistenceRequired();
                    m.setNoAi(true);
                    l.addFreshEntity(m);
                    LOT.add(m);
                }
            });
        }
        int d = t - (lot == 0 ? 90 : 35);
        if (d == 0) {
            photo(mc, "mobs_" + lot + "_00.png");
            srv.execute(() -> LOT.forEach(m -> MobsRagdoll.lancer(srv.overworld(), m, 0, 0.17, 0.23, 0.2)));
        }
        if (d == 6 || d == 13 || d == 30) photo(mc, String.format("mobs_%d_%02d.png", lot, d));
        if (d == 110) {
            int debout = 0;
            StringBuilder noms = new StringBuilder();
            for (Mob m : LOT) {
                if (!MobsRagdoll.parTerre(m) && m.isAlive()) debout++;
                else RagdollWtf.LOGGER.info("AUTOTEST   pas relevé : " + m);
                noms.append(' ').append(EntityType.getKey(m.getType()).getPath());
            }
            RagdollWtf.LOGGER.info("AUTOTEST " + (debout == LOT.size() ? "OK" : "ÉCHEC") + " mobs lot " + lot + " : " + debout + "/" + LOT.size() + " relevés :" + noms);
            photo(mc, "mobs_" + lot + "_fin.png");
            lot++;
            t = 0;
            if (lot * PAR_LOT >= TYPES.size()) prairie = 0;
        }
        t++;
        return false;
    }

    /** Un champ d'herbe, des animaux, et des zombies du désert qui courent après des villageois. */
    private static boolean prairie(Minecraft mc, MinecraftServer srv) {
        int p = prairie++;
        if (p == 0) srv.execute(() -> {
            commandes(srv, "kill @e[type=!player]", "fill -20 101 -20 40 101 20 minecraft:short_grass", "fill -20 101 -20 -20 104 20 minecraft:glass", "fill 40 101 -20 40 104 20 minecraft:glass",
                    "fill -20 101 -20 40 104 -20 minecraft:glass", "fill -20 101 20 40 104 20 minecraft:glass", "tp @a -9 109 0 -90 32", "gamemode creative @a", "tp @a -9 105 0 -90 25");
            for (int i = 0; i < 8; i++)
                commandes(srv, "summon cow " + (i * 3) + " 101 -8", "summon sheep " + (i * 3) + " 101 -4", "summon pig " + (i * 3) + " 101 4", "summon husk " + (i * 3) + " 101 12", "summon villager " + (i * 3) + " 101 0");
            chutesAvant = MobsRagdoll.chutes;
        });
        if (p == 5) mc.player.getAbilities().flying = true;
        if (p == 60 || p == 120 || p == 200 || p == 320) photo(mc, String.format("prairie_%03d.png", p));
        if (p == 400) {
            int n = MobsRagdoll.chutes - chutesAvant;
            RagdollWtf.LOGGER.info("AUTOTEST " + (n > 5 ? "OK" : "ÉCHEC") + " prairie : " + n + " chutes en 20 s avec 40 mobs, " + String.format("%.1f", srv.getAverageTickTimeNanos() / 1e6) + " ms par tick, "
                    + srv.overworld().getEntities(net.minecraft.world.level.entity.EntityTypeTest.forClass(Mob.class), m -> true).size() + " mobs encore en vie, " + mc.getFps() + " ips");
            return true;
        }
        return false;
    }
}
