package com.valomap;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraftforge.client.gui.overlay.ForgeGui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Valorant style scoreboard, shown while TAB is held (it replaces the vanilla player list), and the combat report
 * of the last round on the right of the screen during the buy phase.
 * Your team: live coins, weapon, armor, spike. Enemy team: kills/deaths/assists and the coins they had at the start of
 * the round only (the datapack never sends their weapons or what they spend).
 */
public final class TabRenderer {
    private static final int W = 352;
    private static final int ROW = 17;
    // columns (x inside the table)
    private static final int X_NAME = 23;
    private static final int X_K = 126;
    private static final int X_D = 146;
    private static final int X_A = 166;
    private static final int X_GUN = 188;
    private static final int X_ARMOR = 231;
    private static final int X_CREDS_RIGHT = 302;   // credits are right aligned on this x
    private static final int X_PING_RIGHT = W - 6;  // ping is right aligned on this x
    private static final int COLOR_ATTACK = 0xB0B8454A;
    private static final int COLOR_DEFENSE = 0xB03A9E96;

    private static final class Row {
        PlayerInfo info;
        GameState.Rec rec;
        int index;
        boolean me;
    }

    private TabRenderer() {
    }

    private static List<Row> rows(Minecraft mc, boolean mine) {
        List<Row> out = new ArrayList<>();
        if (mc.getConnection() == null || mc.level == null || mc.player == null) {
            return out;
        }
        String myTeam = mc.player.getTeam().getName();
        for (PlayerInfo info : mc.getConnection().getOnlinePlayers()) {
            String name = info.getProfile().getName();
            PlayerTeam t = mc.level.getScoreboard().getPlayersTeam(name);
            if (t == null || !t.getName().startsWith("valo_") || t.getName().equals(myTeam) != mine) {
                continue;
            }
            Row r = new Row();
            r.info = info;
            r.index = GameState.indexOf(name);
            r.rec = r.index >= 0 ? GameState.recs[r.index] : null;
            r.me = name.equals(mc.player.getGameProfile().getName());
            out.add(r);
        }
        out.sort(Comparator.comparingInt((Row r) -> r.index < 0 ? 99 : r.index));
        return out;
    }

    // ------------------------------------------------------------------ scoreboard (TAB)

    public static void render(ForgeGui gui, GuiGraphics g, float partialTick, int sw, int sh) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.level == null || !GameState.matchActive(mc) || !GameState.teamFresh()) {
            return;
        }
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        if (mc.options.keyPlayerList.isDown()) {
            drawTable(mc, g, sw, sh);
        }
        if (GameState.phase == 1 && GameState.reportFresh()) {
            drawReport(mc, g, sw, sh);
        }
        RenderSystem.disableBlend();
    }

    private static void drawTable(Minecraft mc, GuiGraphics g, int sw, int sh) {
        boolean attacker = GameState.iAmAttacker(mc);
        int myColor = attacker ? COLOR_ATTACK : COLOR_DEFENSE;
        int enemyColor = attacker ? COLOR_DEFENSE : COLOR_ATTACK;
        List<Row> mine = rows(mc, true);
        List<Row> theirs = rows(mc, false);

        int h = 13 + 5 * ROW + 28 + 5 * ROW + 4;
        double scale = Math.min(1.0, Math.min((sh - 50) / (double) h, (sw - 16) / (double) W));
        g.pose().pushPose();
        g.pose().translate((sw - W * scale) / 2.0, 42.0, 0.0);
        g.pose().scale((float) scale, (float) scale, 1.0F);

        int y = 0;
        g.fill(0, y, W, y + h, 0x90101418);
        label(mc, g, "NAME", X_NAME, y + 2);
        labelCenter(mc, g, "K", X_K, y + 2);
        labelCenter(mc, g, "D", X_D, y + 2);
        labelCenter(mc, g, "A", X_A, y + 2);
        label(mc, g, "LOADOUT", X_GUN, y + 2);
        labelRight(mc, g, "CREDS", X_CREDS_RIGHT, y + 2);
        labelRight(mc, g, "PING", X_PING_RIGHT, y + 2);
        y += 13;
        for (int i = 0; i < 5; i++) {
            drawRow(mc, g, i < mine.size() ? mine.get(i) : null, y, myColor, true);
            y += ROW;
        }
        drawBand(mc, g, y, attacker, myColor, enemyColor);
        y += 28;
        for (int i = 0; i < 5; i++) {
            drawRow(mc, g, i < theirs.size() ? theirs.get(i) : null, y, enemyColor, false);
            y += ROW;
        }
        g.pose().popPose();
    }

    private static void label(Minecraft mc, GuiGraphics g, String text, int x, int y) {
        g.drawString(mc.font, text, x, y, 0xFFB0B8C0, false);
    }

    private static void labelCenter(Minecraft mc, GuiGraphics g, String text, int cx, int y) {
        g.drawString(mc.font, text, cx - mc.font.width(text) / 2, y, 0xFFB0B8C0, false);
    }

    private static void labelRight(Minecraft mc, GuiGraphics g, String text, int xr, int y) {
        g.drawString(mc.font, text, xr - mc.font.width(text), y, 0xFFB0B8C0, false);
    }

    private static void right(Minecraft mc, GuiGraphics g, String text, int xr, int y, int color) {
        g.drawString(mc.font, text, xr - mc.font.width(text), y, color, true);
    }

    private static void drawRow(Minecraft mc, GuiGraphics g, Row r, int y, int color, boolean ownTeam) {
        g.fill(0, y, W, y + ROW - 1, color);
        g.fill(W - 40, y, W, y + ROW - 1, 0x38000000);      // ping column a bit darker
        if (r == null) {
            return;
        }
        boolean dead = r.info.getGameMode() == GameType.SPECTATOR;
        PlayerFaceRenderer.draw(g, r.info.getSkinLocation(), 4, y + 2, 12);
        String name = r.info.getProfile().getName();
        String shown = mc.font.plainSubstrByWidth(name, 84);
        g.drawString(mc.font, shown, X_NAME, y + 4, 0xFFFFFFFF, true);
        GameState.Rec rec = r.rec;
        if (rec != null && rec.carrier == 1) {
            // the spike, next to the player who carries it (only sent for your own team)
            g.pose().pushPose();
            g.pose().translate(X_NAME + mc.font.width(shown) + 3, y + 4, 0.0);
            g.pose().scale(0.5F, 0.5F, 1.0F);
            g.renderItem(new ItemStack(Items.BEACON), 0, 0);
            g.pose().popPose();
        }
        if (rec != null) {
            num(mc, g, rec.kills, X_K, y + 4);
            num(mc, g, rec.deaths, X_D, y + 4);
            num(mc, g, rec.assists, X_A, y + 4);
            if (ownTeam && !dead) {
                ResourceLocation gun = Icons.gun(rec.weapon);
                if (gun != null) {
                    int tw = Icons.gunW(rec.weapon);
                    int th = Icons.gunH(rec.weapon);
                    g.blit(gun, X_GUN, y + 2, 38, 12, 0.0F, 0.0F, tw, th, tw, th);
                }
                if (rec.armor > 0) {
                    ResourceLocation arm = rec.armor == 2 ? Icons.HEAVY : Icons.LIGHT;
                    int sz = rec.armor == 2 ? 447 : 256;
                    g.blit(arm, X_ARMOR, y + 2, 12, 12, 0.0F, 0.0F, sz, sz, sz, sz);
                }
            }
            right(mc, g, "\u00A4 " + rec.coins, X_CREDS_RIGHT, y + 4, 0xFFFFFFFF);
        }
        right(mc, g, String.valueOf(r.info.getLatency()), X_PING_RIGHT, y + 4, 0xFFD0D0D0);
        if (dead) {
            g.fill(0, y, W, y + ROW - 1, 0x80000000);
        }
        if (r.me) {
            g.fill(0, y, W, y + 1, 0xFFFFE066);
            g.fill(0, y + ROW - 2, W, y + ROW - 1, 0xFFFFE066);
        }
    }

    private static void num(Minecraft mc, GuiGraphics g, int v, int x, int y) {
        String s = String.valueOf(v);
        g.drawString(mc.font, s, x - mc.font.width(s) / 2, y, 0xFFFFFFFF, true);
    }

    /** Middle band: ATK / DEF score and the history of the rounds (how each round was won). */
    private static void drawBand(Minecraft mc, GuiGraphics g, int y, boolean attacker, int myColor, int enemyColor) {
        g.fill(0, y, W, y + 28, 0xA0000000);
        boolean mineIsA = GameState.iAmTeamA(mc);
        int myScore = mineIsA ? GameState.scoreA : GameState.scoreB;
        int enemyScore = mineIsA ? GameState.scoreB : GameState.scoreA;
        g.drawString(mc.font, attacker ? "ATK" : "DEF", 4, y + 3, attacker ? 0xFFFF7070 : 0xFF70E0D0, true);
        g.drawString(mc.font, String.valueOf(myScore), 32, y + 3, 0xFFFFFFFF, true);
        g.drawString(mc.font, attacker ? "DEF" : "ATK", 4, y + 16, attacker ? 0xFF70E0D0 : 0xFFFF7070, true);
        g.drawString(mc.font, String.valueOf(enemyScore), 32, y + 16, 0xFFFFFFFF, true);
        int x = 52;
        for (int r = 0; r < GameState.hist.length; r++) {
            int code = GameState.hist[r];
            if (code <= 0) {
                break;
            }
            boolean winnerA = (code - 1) / 4 == 0;
            int type = (code - 1) % 4 + 1;
            boolean mineWon = winnerA == mineIsA;
            int iy = mineWon ? y + 3 : y + 16;
            ItemStack icon = switch (type) {
                case 2 -> new ItemStack(Items.TNT);
                case 3 -> new ItemStack(Items.SHEARS);
                case 4 -> new ItemStack(Items.CLOCK);
                default -> new ItemStack(Items.SKELETON_SKULL);
            };
            g.fill(x - 1, iy - 1, x + 9, iy + 9, mineWon ? myColor : enemyColor);
            g.pose().pushPose();
            g.pose().translate(x, iy, 0.0);
            g.pose().scale(0.5F, 0.5F, 1.0F);
            g.renderItem(icon, 0, 0);
            g.pose().popPose();
            x += 12;
            if (x > W - 14) {
                break;
            }
        }
    }

    // ------------------------------------------------------------------ combat report (buy phase)

    /** Damage in real HP (the datapack counts tenths of HP and never counts more than the HP the victim had left). */
    private static String dmg(int units) {
        return String.valueOf(Math.round(units / 10.0f));
    }

    private static void drawReport(Minecraft mc, GuiGraphics g, int sw, int sh) {
        int myIdx = GameState.indexOf(mc.player.getGameProfile().getName());
        if (myIdx < 0) {
            return;
        }
        List<Row> enemies = rows(mc, false);
        boolean any = false;
        for (Row r : enemies) {
            if (r.index >= 0 && (GameState.repOut[r.index] > 0 || GameState.repIn[r.index] > 0)) {
                any = true;
            }
        }
        if (!any && GameState.killedMe == 0) {
            return;
        }
        int pw = 152;
        int rowH = 16;
        int ph = 24 + enemies.size() * rowH;
        int x = sw - pw - 6;
        int y = 60;
        g.fill(x, y, x + pw, y + ph, 0xA0101418);
        g.drawString(mc.font, "LAST ROUND", x + 5, y + 5, 0xFFFFE066, true);
        int colOut = x + 106;     // right edge of the "dealt" column
        int colIn = x + 134;      // right edge of the "taken" column
        g.drawString(mc.font, "DEALT", colOut - mc.font.width("DEALT"), y + 5, 0xFF70E070, false);
        g.drawString(mc.font, "TAKEN", colIn - mc.font.width("TAKEN") + 1, y + 5, 0xFFFF7070, false);
        g.fill(x + 3, y + 16, x + pw - 3, y + 17, 0x40FFFFFF);
        int yy = y + 21;
        for (Row r : enemies) {
            int j = r.index;
            PlayerFaceRenderer.draw(g, r.info.getSkinLocation(), x + 5, yy, 12);
            String name = mc.font.plainSubstrByWidth(r.info.getProfile().getName(), 56);
            g.drawString(mc.font, name, x + 21, yy + 2, 0xFFFFFFFF, false);
            if (j >= 0) {
                String out = dmg(GameState.repOut[j]);
                String in = dmg(GameState.repIn[j]);
                g.drawString(mc.font, out, colOut - mc.font.width(out), yy + 2, 0xFF70E070, false);
                g.drawString(mc.font, in, colIn - mc.font.width(in), yy + 2, 0xFFFF7070, false);
                boolean killedYou = GameState.killedMe == j + 1;
                boolean youKilled = GameState.repKiller[j] == myIdx + 1;
                if (killedYou || youKilled) {
                    g.pose().pushPose();
                    g.pose().translate(x + pw - 15, yy + 1, 0.0);
                    g.pose().scale(0.7F, 0.7F, 1.0F);
                    g.renderItem(new ItemStack(Items.SKELETON_SKULL), 0, 0);
                    g.pose().popPose();
                    g.fill(x + pw - 15, yy + 13, x + pw - 4, yy + 14, killedYou ? 0xFFFF4040 : 0xFF40FF40);
                }
            }
            yy += rowH;
        }
    }
}
