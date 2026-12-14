package io.digisic.bank.platform;

import java.util.List;
import java.util.Map;

/** Domain rules of a vertical. Every method is optional; the generic engine does the rest. */
public interface VerticalHook {

    /** Validate and derive values (totals, reference numbers, availability) before a record is inserted. */
    default void beforeCreate(Ctx c, EntityDef e, Map<String, Object> values) {}

    /** Side effects of a newly inserted record (stock, balances, child rows ...). */
    default void afterCreate(Ctx c, EntityDef e, long id, Map<String, Object> values) {}

    /** Guard an action and/or add column updates to {@code sets}. Throw PlatformException to refuse. */
    default void beforeAction(Ctx c, EntityDef e, Map<String, Object> record, EntityDef.Action a, Map<String, Object> sets) {}

    default void afterAction(Ctx c, EntityDef e, Map<String, Object> record, EntityDef.Action a) {}

    /** Called before a catalogue row is updated by an administrator. */
    default void beforeUpdate(Ctx c, EntityDef e, long id, Map<String, Object> values) {}

    /** Price the basket: fill subtotal/total (and fees, discounts) on the order values. */
    default void priceBasket(Ctx c, VerticalDef.Basket b, Map<String, Object> order, List<BasketLine> lines) {
        java.math.BigDecimal sub = java.math.BigDecimal.ZERO;
        for (BasketLine l : lines) sub = sub.add(l.lineTotal());
        order.put(b.subtotalColumn, sub);
        order.put(b.totalColumn, sub);
    }

    /** Prices the basket for display only (coupon preview in the basket): must not change any data. Defaults to priceBasket. */
    default void previewBasket(Ctx c, VerticalDef.Basket b, Map<String, Object> order, List<BasketLine> lines) {
        priceBasket(c, b, order, lines);
    }

    default void afterCheckout(Ctx c, VerticalDef.Basket b, long orderId, Map<String, Object> order, List<BasketLine> lines) {}

    /** Repair derived counters (seats left, slots booked ...) after bulk deletes or resets. */
    default void reconcile(Ctx c) {}

    /** Load shared demo data (catalogue, slots ...). Called when the vertical has never been seeded, and on reset. */
    default void seed(Seeder s) {}

    /** Runs at every startup for verticals that were seeded earlier: add catalogue data introduced by a newer release. */
    default void topUp(Seeder s) {}

    /** Create realistic personal sample data for a user (orders, policies, appointments ...). */
    default void seedUser(Seeder s, String username) {}
}
