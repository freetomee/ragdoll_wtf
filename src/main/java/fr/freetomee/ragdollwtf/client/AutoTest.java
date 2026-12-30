package fr.freetomee.ragdollwtf.client;

import fr.freetomee.ragdollwtf.RagdollWtf;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

/** Test automatique, seulement sur GitHub (-Dragdollwtf.autotest=true) : fait trébucher le joueur sur tout et prend des captures. */
final class AutoTest {
    private static final boolean ACTIF = Boolean.getBoolean("ragdollwtf.autotest");

    /** Une chute à provoquer. attendu = morceau du message, null = ne doit PAS tomber. */
    private record Scene(String nom, String attendu, boolean course, boolean accroupi, boolean saut, boolean photos, String... commandes) {
    }

    private static final List<Scene> SCENES = new ArrayList<>();
    private static int scene = -2, t, attente = 100, fin, echecs, debutChute, dernierTick;
    private static boolean tombe, mort;
    private static float vieAvant, vieMin;
    private static double xAvant, yAvant, yMin;
    private static int objetsAvant;
    static String message = "";

    private AutoTest() {
    }

    private static final String SOL = "fill -6 150 -6 60 150 6 minecraft:grass_block";
    private static final String VIDE = "fill -6 151 -6 60 158 6 minecraft:air";
    private static final String DEPART = "tp @a 0.5 151 0.5 -90 12";

    static {
        SCENES.add(new Scene("pixel", "over 1 pixel of Grass Block", false, false, false, true, "fill -6 150 -6 4 150 6 minecraft:dirt_path", "tp @a 0.5 150.9375 0.5 -90 12"));
        SCENES.add(new Scene("herbe", "Short Grass", true, false, false, true, "setblock 5 151 0 minecraft:short_grass", DEPART));
        SCENES.add(new Scene("dalle", "over 8 pixels of Oak Slab", false, false, false, true, "fill 4 151 -1 4 151 1 minecraft:oak_slab", DEPART));
        SCENES.add(new Scene("tapis", "over 1 pixel of Red Carpet", false, false, false, false, "fill 4 151 -1 4 151 1 minecraft:red_carpet", DEPART));
        SCENES.add(new Scene("lit", "over 9 pixels of Orange Bed", false, false, false, false, "setblock 4 151 0 minecraft:orange_bed[facing=east,part=foot]", "setblock 5 151 0 minecraft:orange_bed[facing=east,part=head]", DEPART));
        SCENES.add(new Scene("marche_ratee", "misjudged a step down onto Grass Block", false, false, false, false, "fill -6 151 -6 4 151 6 minecraft:stone", "tp @a 0.5 152 0.5 -90 12"));
        SCENES.add(new Scene("objet", "over Melon Slice", false, false, false, false, "summon item 5.5 151 0.5 {Item:{id:\"minecraft:melon_slice\",count:1},PickupDelay:200s}", DEPART));
        SCENES.add(new Scene("lapin", "over Rabbit", false, false, false, true, "summon rabbit 5.5 151 0.5 {NoAI:1b}", DEPART));
        SCENES.add(new Scene("mur", "straight into a wall", true, false, false, true, "fill 8 151 -3 8 154 3 minecraft:stone", DEPART));
        SCENES.add(new Scene("souffle_du_dragon", "over Dragon's Breath", false, false, false, false,
                "summon area_effect_cloud 5.5 151 0.5 {Radius:1.5f,Duration:300,custom_particle:{type:\"minecraft:dragon_breath\"}}", DEPART));
        SCENES.add(new Scene("accroupi", null, false, true, false, false, "fill 2 151 -1 9 151 1 minecraft:short_grass", DEPART));
        SCENES.add(new Scene("percute", "collided", false, false, false, true, DEPART, "!percute"));
        SCENES.add(new Scene("pixel_en_sautant", null, false, false, true, false, "fill 4 151 -6 60 151 6 minecraft:red_carpet", DEPART));
        SCENES.add(new Scene("escaliers_descente", "", true, false, false, true, "fill -6 150 -6 60 150 6 minecraft:air",
                "fill -6 150 -6 3 150 6 minecraft:grass_block", "setblock 3 151 0 minecraft:fern",
                "fill 4 149 -6 4 149 6 minecraft:stone", "fill 5 148 -6 5 148 6 minecraft:stone", "fill 6 147 -6 6 147 6 minecraft:stone", "fill 7 146 -6 7 146 6 minecraft:stone",
                "fill 8 145 -6 8 145 6 minecraft:stone", "fill 9 144 -6 9 144 6 minecraft:stone", "fill 10 143 -6 10 143 6 minecraft:stone", "fill 11 142 -6 11 142 6 minecraft:stone",
                "fill 12 141 -6 12 141 6 minecraft:stone", "fill 13 140 -6 40 140 6 minecraft:grass_block", DEPART));
        SCENES.add(new Scene("falaise", "", true, false, false, true, "fill 4 140 -6 60 150 6 minecraft:air", "fill -6 100 -10 40 100 10 minecraft:grass_block", "setblock 3 151 0 minecraft:fern", DEPART));
    }

    static void tick(Minecraft mc) {
        if (!ACTIF) return;
        if (mc.player == null || mc.level == null) return;
        if (attente > 0) {
            attente--;
            return;
        }
        if (scene >= SCENES.size()) {
            if (fin > 0 && --fin == 0) mc.stop();
            if (fin < 0 && TestMobs.tick(mc)) {
                RagdollWtf.LOGGER.info("AUTOTEST TERMINÉ : " + echecs + " échec(s) joueur");
                fin = 40;
            }
            return;
        }
        if (scene < 0) {
            if (++scene == -1) {
                // on charge d'abord le terrain
                commandes(mc, "time set noon", "difficulty peaceful", "gamemode creative @a", "tp @a 10 170 0");
                attente = 120;
            } else {
                scene = -1;
                commandes(mc, "gamemode survival @a");
                suivante(mc);
            }
            return;
        }
        Scene s = SCENES.get(scene);
        t++;
        if (t == 5) {
            // on laisse le monde se charger autour du joueur
            objetsAvant = compter(mc);
        }
        if (t == 24) {
            vieAvant = vieMin = mc.player.getHealth();
            xAvant = mc.player.getX();
            yAvant = yMin = mc.player.getY();
            mc.options.keyUp.setDown(true);
            mc.options.keySprint.setDown(s.course);
            mc.options.keyShift.setDown(s.accroupi);
            mc.options.keyJump.setDown(s.saut);
            // un autre joueur nous rentre dedans (envoyé par le serveur, comme en multijoueur)
            if (List.of(s.commandes).contains("!percute")) {
                mc.options.keyUp.setDown(false);
                var srv = mc.getSingleplayerServer();
                int id = mc.player.getId();
                srv.execute(() -> net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(srv.getPlayerList().getPlayers().get(0),
                        new fr.freetomee.ragdollwtf.Reseau.Percute(id, 0.28f, 0)));
            }
        }
        if (t < 24) return;
        yMin = Math.min(yMin, mc.player.getY());
        vieMin = Math.min(vieMin, mc.player.getHealth());
        if (MaChute.enCours()) {
            if (!tombe) {
                tombe = true;
                debutChute = t;
                RagdollWtf.LOGGER.info("AUTOTEST " + s.nom + " : « " + message + " » en x=" + String.format("%.2f", mc.player.getX()) + ", caméra " + mc.options.getCameraType());
                mc.options.keyUp.setDown(false);
                mc.options.keySprint.setDown(false);
            }
            int d = t - debutChute;
            // on regarde de côté pour bien voir la chute
            mc.player.setYRot(-20);
            mc.player.setXRot(15);
            if (s.photos && (d == 4 || d == 9 || d == 14 || d == 20 || d == 30 || d == 45)) photo(mc, String.format("%02d_%s_%02d.png", scene, s.nom, d));
        }
        if (mc.player.isDeadOrDying() && !mort) {
            mort = true;
            dernierTick = t;
            RagdollWtf.LOGGER.info("AUTOTEST " + s.nom + " : mort");
        }
        if (mort && t == dernierTick + 6) photo(mc, String.format("%02d_%s_mort.png", scene, s.nom));
        boolean fini = tombe && !MaChute.enCours() || mort && t > dernierTick + 12;
        if (fini && dernierTick == 0) dernierTick = t;
        if (fini && (mort || t == dernierTick + 3) || t > (tombe ? 460 : 110)) bilan(mc, s);
    }

    private static void bilan(Minecraft mc, Scene s) {
        boolean bon = s.attendu == null ? !tombe : tombe && message.contains(s.attendu);
        if (s.nom.equals("falaise")) bon &= mort;
        else if (tombe && !mort) bon &= vieMin < vieAvant && mc.options.getCameraType().isFirstPerson();
        if (!bon) echecs++;
        RagdollWtf.LOGGER.info("AUTOTEST " + (bon ? "OK " : "ÉCHEC ") + s.nom + " : durée " + (tombe ? dernierTick - debutChute : 0) + " ticks, vie " + vieAvant + " → " + vieMin
                + ", distance " + String.format("%.1f", mc.player.getX() - xAvant) + ", descente " + String.format("%.1f", yAvant - yMin) + ", objets restants " + compter(mc) + "/" + objetsAvant
                + ", objets au sol " + mc.level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new AABB(-50, 60, -50, 90, 200, 50)).size());
        suivante(mc);
    }

    private static int compter(Minecraft mc) {
        int n = 0;
        for (int i = 0; i < 36; i++) n += mc.player.getInventory().getItem(i).getCount();
        return n;
    }

    private static void suivante(Minecraft mc) {
        mc.options.keyUp.setDown(false);
        mc.options.keySprint.setDown(false);
        mc.options.keyShift.setDown(false);
        mc.options.keyJump.setDown(false);
        if (mc.player.isDeadOrDying()) {
            mc.player.respawn();
            mc.setScreen(null);
        }
        scene++;
        t = 0;
        dernierTick = 0;
        tombe = mort = false;
        message = "";
        if (scene >= SCENES.size()) {
            fin = -1;
            return;
        }
        attente = scene == 0 ? 60 : 10;
        commandes(mc, "kill @e[type=!player]", "effect clear @a", "effect give @a minecraft:instant_health 1 10 true", VIDE, SOL,
                "clear @a", "item replace entity @a hotbar.0 with iron_sword", "item replace entity @a hotbar.1 with cobblestone 45", "item replace entity @a hotbar.2 with bread 12",
                "item replace entity @a hotbar.4 with oak_planks 30", "item replace entity @a hotbar.6 with iron_pickaxe", "item replace entity @a hotbar.8 with torch 20",
                "item replace entity @a inventory.4 with diamond 7",
                scene == 7 ? "item replace entity @a armor.chest with iron_chestplate" : "item replace entity @a armor.chest with air",
                scene == 7 ? "item replace entity @a armor.head with iron_helmet" : "item replace entity @a armor.head with air",
                scene == 7 ? "item replace entity @a armor.legs with iron_leggings" : "item replace entity @a armor.legs with air");
        commandes(mc, SCENES.get(scene).commandes);
    }

    private static void commandes(Minecraft mc, String... cs) {
        MinecraftServer srv = mc.getSingleplayerServer();
        if (srv == null) return;
        srv.execute(() -> {
            for (String c : cs) if (!c.startsWith("!")) srv.getCommands().performPrefixedCommand(srv.createCommandSourceStack().withSuppressedOutput(), c);
        });
    }

    private static void photo(Minecraft mc, String nom) {
        Screenshot.grab(mc.gameDirectory, nom, mc.getMainRenderTarget(), 1, m -> {
        });
    }
}
