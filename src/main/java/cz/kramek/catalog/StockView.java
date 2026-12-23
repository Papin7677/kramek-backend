package cz.kramek.catalog;

public record StockView(long skuId, String code, String name, int stockOnHand, int stockReserved, int available) {}
