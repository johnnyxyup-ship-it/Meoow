package dev.azoolotl.godforged.item;

import dev.azoolotl.godforged.gem.Ability;
import dev.azoolotl.godforged.gem.Gem;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** One unique, readable description per gem: a short lore, then what G, H and the passive do. */
public final class GemLore {
    private record Info(String lore, String g, String h, String passive) {}

    private static final Map<String, Info> INFO = new LinkedHashMap<>();

    static {
        INFO.put("godforged", new Info("The first crystal, cut from the primordial source of creation. It remembers when the world was whole.",
                "Soar along your camera for 7 s, shattering blocks and dragging enemies with you (6 damage per second).",
                "Lift nearby enemies into the air and strike them six times, then drop them.",
                "Strength, Speed and Resistance II. Immune to fire, wither and falls."));
        INFO.put("crimson", new Info("A demon's heart turned to stone. It hungers for the next strike.",
                "Rise, lock on and dive onto a target again and again. Each hit lands harder, but dives can be dodged.",
                "Charge in the air, then crash down in a burning shockwave.",
                "Strength II and Resistance II."));
        INFO.put("azure_void", new Info("A shard of the space between stars, still falling.",
                "Open a rift that drags enemies in, then collapses and hurls them outward.",
                "Call down up to eight homing meteors that carve craters.",
                "Speed III."));
        INFO.put("vitalis", new Info("The last seed of the first forest. It refuses to let its bearer die.",
                "A healing wave: heals and cleanses you, shields allies and burns the undead.",
                "8 seconds of heavy defence that heals you from the damage you take.",
                "Permanent Health Boost III, regeneration pulses and Absorption. Cheats death once every 5 minutes."));
        INFO.put("dominion", new Info("A crown that never knew a master, only servants.",
                "Summon up to five diamond-axe Piglin Brutes that defend you.",
                "Summon a persistent Warden that hunts your enemies.",
                "Strength I and Resistance I."));
        INFO.put("cataclysm", new Info("Forged in a dying star. It was made to end things.",
                "57 TNT gather above the target, fan out into four rings and fall. Each blasts half a second after landing.",
                "A spear from the sky carves a deep shaft and hurls survivors out of it.",
                "Strength II and Resistance I."));
        INFO.put("tempest", new Info("A storm that learned to think. It answers to whoever dares to hold it.",
                "For 10 seconds, cyan lightning strikes everything near you and ignores armour.",
                "Mark enemies, then five heavy armour-piercing strikes and 15 seconds of debuffs.",
                "Critical hits have a 20% chance to call lightning."));
        INFO.put("chronos", new Info("A broken clock that still keeps perfect time, but only for its holder.",
                "Enemies inside a zone live at one third speed: slow steps, slow eating, slow everything.",
                "Return to where you stood 4 seconds ago and recover part of the health you lost.",
                "Resistance II."));
        INFO.put("umbra", new Info("The shadow the first gem cast. It cannot be seen, only felt.",
                "Blink through enemies in a line, cutting them down and blinding them.",
                "8 seconds of night: enemies are blinded and drained, you are invisible. Then it collapses inward.",
                "Night Vision. Strength I, and Strength II in the dark."));
        INFO.put("glacies", new Info("Winter condensed into one flawless crystal. Frostbane to its enemies.",
                "A frost nova that freezes enemies and seals them in ice.",
                "A 10 second blizzard that slows enemies and drops ice spears on them.",
                "Resistance I. Immune to freezing. Whoever hits you is chilled."));
        INFO.put("mirage", new Info("A reflection that learned to walk away from its mirror.",
                "Summon copies of yourself with your gear. They move and fight like you. Only one is real.",
                "Stun, blur and scramble every enemy nearby, give them every curse and stop them from hurting anyone.",
                "20% chance to evade an attack completely."));
        INFO.put("kragon", new Info("The ember of a dragon that refused to die.",
                "Mark an area: enemies are stunned while dragon fangs shred their armour.",
                "Dragon pillars erupt beneath enemies and scar the land. A dragon head burns survivors from the top.",
                "Resists freezing. Faster on snow and ice."));
        INFO.put("shogun_blade", new Info("A blade forged for war by the last guardian of the gems.",
                "Dash forward in one drawing cut, slashing everything in your path.",
                "A whirlwind of crimson cuts that ends with a shockwave.",
                "Bloodthirst: heal for a share of the damage you deal."));
    }

    private GemLore() {}

    public static List<String> wrap(String text, int max) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            if (line.length() + word.length() + 1 > max && line.length() > 0) {
                out.add(line.toString());
                line.setLength(0);
            }
            if (line.length() > 0) line.append(' ');
            line.append(word);
        }
        if (line.length() > 0) out.add(line.toString());
        return out;
    }

    public static boolean has(String id) {
        return INFO.containsKey(id);
    }

    public static List<Text> lines(Gem gem, boolean unattuned) {
        return lines(gem.id, gem.color, gem.ability(1), gem.ability(2), unattuned);
    }

    public static List<Text> lines(String id, int color, Ability g, Ability h, boolean unattuned) {
        List<Text> out = new ArrayList<>();
        Info info = INFO.get(id);
        if (unattuned) out.add(Text.literal("Unattuned - right-click to bind it to you").formatted(Formatting.RED, Formatting.BOLD));
        if (info == null) return out;
        for (String l : wrap(info.lore(), 40)) out.add(Text.literal(l).formatted(Formatting.GRAY, Formatting.ITALIC));
        out.add(Text.literal(" "));
        addAbility(out, "G", g.name(), info.g(), color);
        addAbility(out, "H", h.name(), info.h(), color);
        out.add(Text.literal("Passive").formatted(Formatting.GREEN, Formatting.BOLD));
        for (String l : wrap(info.passive(), 38)) out.add(Text.literal("  " + l).formatted(Formatting.GREEN));
        return out;
    }

    private static void addAbility(List<Text> out, String key, String name, String desc, int color) {
        MutableText head = Text.literal(key + " - ").formatted(Formatting.GOLD)
                .append(Text.literal(name).setStyle(Style.EMPTY.withColor(color).withBold(true)));
        out.add(head);
        for (String l : wrap(desc, 38)) out.add(Text.literal("  " + l).formatted(Formatting.WHITE));
    }
}
