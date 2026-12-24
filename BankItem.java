package com.aibankorganizer;

final class BankItem
{
    final int id;
    final String name;
    final int quantity;

    BankItem(int id, String name, int quantity)
    {
        if (id <= 0 || name == null || quantity < 0) throw new IllegalArgumentException("Invalid bank item");
        this.id = id;
        this.name = name;
        this.quantity = quantity;
    }
}
