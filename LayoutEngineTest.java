package com.aibankorganizer;

import java.util.*;
import java.util.stream.Collectors;
import org.junit.Test;
import static org.junit.Assert.*;

public class LayoutEngineTest
{
    private static List<BankItem> bank()
    {
        return Arrays.asList(new BankItem(995,"Coins",4000000), new BankItem(4151,"Abyssal whip",1),
            new BankItem(385,"Shark",80), new BankItem(561,"Nature rune",1200), new BankItem(1359,"Rune axe",1),
            new BankItem(2440,"Super strength(4)",10), new BankItem(8013,"Teleport to house",99),
            new BankItem(5295,"Ranarr seed",5), new BankItem(450,"Unfamiliar item",0));
    }

    @Test public void threeCompleteAndDistinctPlans()
    {
        List<BankItem> source = bank();
        Set<Integer> expected = source.stream().map(i -> i.id).collect(Collectors.toSet());
        List<LayoutEngine.Plan> plans = LayoutEngine.generate(source, Collections.emptyMap(), false);
        assertEquals(3, plans.size());
        Set<String> layouts = new HashSet<>();
        for (LayoutEngine.Plan p : plans)
        {
            assertEquals(source.size(), p.count()); assertEquals(expected, p.ids());
            Set<Integer> verified = new HashSet<>();
            for (int id : p.positions()) if (id != -1) assertTrue("Duplicate or unknown ID", expected.contains(id) && verified.add(id));
            assertEquals(expected, verified);
            layouts.add(Arrays.toString(p.positions()));
        }
        assertEquals(3, layouts.size()); assertEquals(source.size(), plans.get(2).positions().length);
    }

    @Test public void largeBankNoDuplicatesOrLoss()
    {
        List<BankItem> items = new ArrayList<>();
        for (int i = 1; i <= 1000; i++) items.add(new BankItem(i, "Item " + i, i));
        items.add(new BankItem(5,"Item 5",0));
        for (LayoutEngine.Plan p : LayoutEngine.generate(items, Collections.emptyMap(), false))
        { assertEquals(1000, p.count()); assertEquals(1000, p.ids().size()); }
    }

    @Test public void basicCategoryRules()
    {
        assertEquals(LayoutEngine.Category.TOOLS, LayoutEngine.classify(new BankItem(1,"Rune axe",1)));
        assertEquals(LayoutEngine.Category.RUNES, LayoutEngine.classify(new BankItem(2,"Nature rune",1)));
        assertEquals(LayoutEngine.Category.MELEE, LayoutEngine.classify(new BankItem(3,"Abyssal whip",1)));
        assertEquals(LayoutEngine.Category.POTIONS, LayoutEngine.classify(new BankItem(4,"Prayer potion(4)",1)));
        assertEquals(LayoutEngine.Category.SEEDS, LayoutEngine.classify(new BankItem(5,"Ranarr seed",0)));
        assertEquals(LayoutEngine.Category.TELEPORTS, LayoutEngine.classify(new BankItem(6,"Teleport to house",20)));
        assertEquals(LayoutEngine.Category.MISC, LayoutEngine.classify(new BankItem(7,"Unfamiliar item",0)));
    }

    @Test public void aiOverrideAndMissingIdsFallback()
    {
        List<BankItem> items = bank();
        Map<Integer, LayoutEngine.Category> result = AiClassifier.parse("{\"groups\":[{\"category\":\"MAGIC\",\"ids\":[450]}]}", items);
        assertEquals(LayoutEngine.Category.MAGIC, result.get(450));
        LayoutEngine.Plan plan = LayoutEngine.generate(items,result,true).get(0);
        assertTrue(plan.ai); assertEquals(items.size(),plan.count());
        assertTrue(plan.groups.stream().filter(g -> g.title.equals("Magic")).findFirst().get().items.stream().anyMatch(i -> i.id == 450));
    }

    @Test(expected = IllegalArgumentException.class) public void inventedIdRejected()
    { AiClassifier.parse("{\"groups\":[{\"category\":\"MAGIC\",\"ids\":[12345678]}]}", bank()); }

    @Test(expected = IllegalArgumentException.class) public void duplicateIdRejected()
    { AiClassifier.parse("{\"groups\":[{\"category\":\"MAGIC\",\"ids\":[450,450]}]}", bank()); }

    @Test public void promptOmitsQuantities()
    { String prompt = AiClassifier.instructions(bank()); assertTrue(prompt.contains("Abyssal whip")); assertFalse(prompt.contains("4000000")); assertFalse(prompt.contains("quantity")); }

    @Test(expected = IllegalArgumentException.class) public void invalidCategoryRejected()
    { AiClassifier.parse("{\"groups\":[{\"category\":\"INVENTED\",\"ids\":[450]}]}", bank()); }
}
