package com.aibankorganizer;

import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

final class LayoutEngine
{
    enum Category
    {
        CURRENCY("Valuables"), MELEE("Melee"), RANGED("Ranged"), MAGIC("Magic"),
        FOOD("Food"), POTIONS("Potions"), RUNES("Runes"), TELEPORTS("Teleports"),
        TOOLS("Skilling tools"), HERBS("Herblore"), MATERIALS("Resources"), SEEDS("Farming"),
        QUESTS("Quests & clues"), MISC("Other / review");
        final String label;
        Category(String label) { this.label = label; }
    }

    enum Style
    {
        TRADITIONAL("Traditional", "Combat, supplies, skills, quests and valuables in separate sections"),
        EFFICIENCY("Efficiency", "Daily-use supplies and teleports first, then gear and resources"),
        COMPACT("Clean & compact", "Fewer gaps, with related item types grouped together");
        final String title, description;
        Style(String title, String description) { this.title = title; this.description = description; }
        @Override public String toString() { return title; }
    }

    static final class Group
    {
        final String title;
        final List<BankItem> items;
        Group(String title, List<BankItem> items) { this.title = title; this.items = Collections.unmodifiableList(new ArrayList<>(items)); }
    }

    static final class Plan
    {
        final Style style;
        final List<Group> groups;
        final boolean ai;
        Plan(Style style, List<Group> groups, boolean ai) { this.style = style; this.groups = Collections.unmodifiableList(new ArrayList<>(groups)); this.ai = ai; }
        int count() { return groups.stream().mapToInt(g -> g.items.size()).sum(); }
        Set<Integer> ids() { return groups.stream().flatMap(g -> g.items.stream()).map(i -> i.id).collect(Collectors.toSet()); }
        int[] positions()
        {
            List<Integer> result = new ArrayList<>();
            for (Group group : groups)
            {
                if (style != Style.COMPACT && !result.isEmpty()) while (result.size() % 8 != 0) result.add(-1);
                for (BankItem item : group.items) result.add(item.id);
            }
            return result.stream().mapToInt(Integer::intValue).toArray();
        }
    }

    private static boolean has(String name, String regex) { return Pattern.compile("(?:" + regex + ")", Pattern.CASE_INSENSITIVE).matcher(name).find(); }

    static Category classify(BankItem item)
    {
        String n = item.name.toLowerCase(Locale.ROOT);
        if (has(n,"^coins$|^platinum token|^blood money|^gold leaf|^bond$|^old school bond")) return Category.CURRENCY;
        if (has(n,"teleport|teleportation|^amulet of glory|^ring of dueling|^games necklace|^skills necklace|^combat bracelet|^necklace of passage|^digsite pendant|^xeric.s talisman|^drakan.s medallion|^slayer ring|^royal seed pod")) return Category.TELEPORTS;
        if (has(n,"\\brune$|\\brune pouch|^rune essence|^pure essence|^daeyalt essence|^scarred extract")) return Category.RUNES;
        if (has(n,"potion|antidote|antipoison|antivenom|anti-venom|super restore|super strength|super attack|super defence|ranging mix|saradomin brew|zamorak brew|stamina mix|\\(unf\\)|\\bbrew\\b|divine .*\\([1-4]\\)")) return Category.POTIONS;
        if (has(n,"^raw |^uncooked |^burnt |^grimy |^cleaning cloth"))
            return n.startsWith("grimy") ? Category.HERBS : Category.MATERIALS;
        if (has(n,"^shark$|^manta ray$|^anglerfish$|^karambwan$|^cooked karambwan$|^monkfish$|^lobster$|^swordfish$|^tuna$|^salmon$|^trout$|^bass$|^sea turtle$|^cake|pie$|pizza$|^bread$|^summer pie|^jug of wine|^potato with cheese|^tuna potato|^purple sweets")) return Category.FOOD;
        if (has(n,"\\bseed(s)?$|\\bsapling$|^compost|^supercompost|^ultracompost|^plant pot|^watering can|^seed dibber")) return Category.SEEDS;
        if (has(n,"\\b(guam|marrentill|tarromin|harralander|ranarr|toadflax|irit|avantoe|kwuarm|snapdragon|cadantine|lantadyme|dwarf weed|torstol|vial of water|limpwurt root|snape grass|red spiders. eggs|eye of newt|unicorn horn dust|crushed nest|white berries)\\b")) return Category.HERBS;
        if (has(n,"pickaxe|hatchet|\\baxe$|^hammer$|^chisel$|^knife$|^tinderbox$|^fishing rod|^fly fishing rod|^harpoon|^fishing net|^small fishing net|^lobster pot|^rake$|^spade$|^secateurs|^magic secateurs|^needle$|^saw$|^mould$| mould$|^pestle and mortar|^bird snare|^box trap|^butterfly net|^cannonball mould|^dwarven multicannon|^skilling")) return Category.TOOLS;
        if (has(n,"clue scroll|casket|^quest |^quest point|^enchanted key|^ghostspeak amulet|^monkey greegree|^examine|^journal|^diary|^letter$")) return Category.QUESTS;
        if (has(n,"\\blogs?$|\\bore$|\\bbar$|\\bun cut|^uncut |\\bplank$|\\bhides?$|leather|\\bdragonhide$|\\bfeather(s)?$|\\bthread$|\\bflax$|bow string|\\bbones$|^ashes$|^coal$|^sandstone|^granite|^bucket of|^pot of|^limestone|^clay$|^soft clay|^unpowered orb|^fishing bait")) return Category.MATERIALS;
        if (has(n,"crossbow|shortbow|longbow|\\bbow$|\\barrows?$|\\bbolts?$|\\bdarts?$|\\bjavelin|\\bchinchompa|blowpipe|\\bd.hid(e)?\\b|karil|armadyl|masori|ranger boots|ava.s|archers ring|twisted bow|venator bow|crystal bow|crystal armour|crystal helm")) return Category.RANGED;
        if (has(n,"staff|\\bwand$|\\btome of|ancestral|mystic|ahrim|virtus|infinity (?:hat|top|bottom|boots|gloves)|seers ring|occult necklace|tormented bracelet|mage.s book|harmonised orb|trident|shadow of tumeken|tumeken.s shadow")) return Category.MAGIC;
        if (has(n,"sword|scimitar|dagger|whip|mace|warhammer|battleaxe|halberd|hasta|spear|claws|rapier|fang|scythe|platebody|platelegs|full helm|med helm|defender|kiteshield|sq shield|bandos|torva|justiciar|verac|dharok|guthan|torag|berserker ring|fire cape|infernal cape|fighter torso|dragon boots|primordial boots|amulet of fury")) return Category.MELEE;
        return Category.MISC;
    }

    private static final Comparator<BankItem> ITEM_ORDER = Comparator.comparing((BankItem i) -> i.name.replaceFirst("\\s*\\([0-9]+\\)$", ""), String.CASE_INSENSITIVE_ORDER)
        .thenComparing((BankItem i) -> i.name, String.CASE_INSENSITIVE_ORDER).thenComparingInt(i -> i.id);

    static List<Plan> generate(List<BankItem> items, Map<Integer, Category> assignment, boolean ai)
    {
        Map<Integer, BankItem> unique = new LinkedHashMap<>();
        for (BankItem i : items) unique.putIfAbsent(i.id, i);
        Map<Category, List<BankItem>> buckets = new EnumMap<>(Category.class);
        for (Category c : Category.values()) buckets.put(c, new ArrayList<>());
        for (BankItem i : unique.values()) buckets.get(assignment.getOrDefault(i.id, classify(i))).add(i);
        for (List<BankItem> group : buckets.values()) group.sort(ITEM_ORDER);
        List<Plan> plans = new ArrayList<>();
        for (Style s : Style.values())
        {
            List<Group> groups = new ArrayList<>();
            if (s == Style.TRADITIONAL)
            {
                for (Category c : Category.values()) add(groups, c.label, buckets, c);
            }
            else if (s == Style.EFFICIENCY)
            {
                add(groups, "Quick access", buckets, Category.CURRENCY, Category.TELEPORTS, Category.FOOD, Category.POTIONS, Category.RUNES);
                add(groups, "Melee", buckets, Category.MELEE);
                add(groups, "Ranged", buckets, Category.RANGED);
                add(groups, "Magic", buckets, Category.MAGIC);
                add(groups, "Skill supplies", buckets, Category.TOOLS, Category.HERBS, Category.SEEDS, Category.MATERIALS);
                add(groups, "Quest & clue", buckets, Category.QUESTS);
                add(groups, "Other / review", buckets, Category.MISC);
            }
            else
            {
                add(groups, "Gear", buckets, Category.MELEE, Category.RANGED, Category.MAGIC);
                add(groups, "Consumables", buckets, Category.FOOD, Category.POTIONS, Category.RUNES, Category.TELEPORTS);
                add(groups, "Skilling", buckets, Category.TOOLS, Category.MATERIALS, Category.HERBS, Category.SEEDS);
                add(groups, "Valuables", buckets, Category.CURRENCY);
                add(groups, "Quest & other", buckets, Category.QUESTS, Category.MISC);
            }
            Plan p = new Plan(s, groups, ai);
            if (p.count() != unique.size() || !p.ids().equals(unique.keySet())) throw new IllegalStateException("Layout is incomplete or contains duplicates");
            plans.add(p);
        }
        return plans;
    }

    private static void add(List<Group> groups, String name, Map<Category, List<BankItem>> buckets, Category... categories)
    {
        List<BankItem> list = new ArrayList<>();
        for (Category c : categories) list.addAll(buckets.get(c));
        if (!list.isEmpty()) groups.add(new Group(name, list));
    }
}
