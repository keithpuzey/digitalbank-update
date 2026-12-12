package io.digisic.bank.platform;

import java.math.BigDecimal;

/** One line of a basket being checked out. */
public class BasketLine {
    public final long productId;
    public final String name;
    public final int qty;
    public final BigDecimal unitPrice;

    public BasketLine(long productId, String name, int qty, BigDecimal unitPrice) {
        this.productId = productId; this.name = name; this.qty = qty; this.unitPrice = unitPrice;
    }

    public BigDecimal lineTotal() { return unitPrice.multiply(BigDecimal.valueOf(qty)); }
    public long getProductId() { return productId; }
    public String getName() { return name; }
    public int getQty() { return qty; }
    public BigDecimal getUnitPrice() { return unitPrice; }
}
