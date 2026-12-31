package io.digisic.bank.platform.verticals;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import io.digisic.bank.platform.*;

/** DigiGrocer: aisles of products, a basket and delivery-slot booking with capacity, substitutions and order progress. */
@Component
public class GroceryVertical implements VerticalModule {

    private final VerticalDef def = build();

    @Override
    public VerticalDef definition() { return def; }

    private static VerticalDef build() {
        VerticalDef v = new VerticalDef("grocery", "DigiGrocer", "Retail - Groceries", "fa-shopping-basket", "#2e9e4f", "#17602d")
                .look("top", "grocer", "storefront")
                .tagline("Weekly shop with delivery slots")
                .intro("Fill a basket from the aisles, choose a delivery window with limited capacity and decide how substitutions are handled.")
                .highlight("Aisle browsing & dietary filters", "Delivery slot capacity", "Substitution preferences", "Picking to delivery tracking");

        v.entity(EntityDef.catalog("product", "grocery_product", "Product", "Products", "fa-lemon-o")
                .text("sku", "SKU").req().len(40)
                .text("name", "Name").req().len(160)
                .select("aisle", "Aisle", "Fruit & Veg", "Bakery", "Dairy & Eggs", "Meat & Fish", "Pantry", "Frozen", "Drinks", "Household").req()
                .text("unit", "Unit").len(30)
                .money("price", "Price").req()
                .intf("stock", "In stock").req().range(0, 100000)
                .flag("organic", "Organic")
                .select("dietary", "Dietary", "None", "Vegan", "Vegetarian", "Gluten free", "Halal", "Kosher")
                .area("description", "Description").len(400).hide()
                .flag("active", "Available").def("1")
                .grid().title("name").subtitle("unit").badge("aisle").price("price")
                .search("name", "sku", "description").facets("aisle", "dietary")
                .list("sku", "name", "aisle", "unit", "price", "stock", "organic").order("aisle, name"));

        v.entity(EntityDef.catalog("slot", "grocery_slot", "Delivery slot", "Delivery slots", "fa-clock-o")
                .text("slot_label", "Label").req().len(80)
                .date("slot_date", "Date").req()
                .select("window_label", "Window", "08:00 - 10:00", "10:00 - 12:00", "12:00 - 14:00", "16:00 - 18:00", "18:00 - 20:00").req()
                .intf("capacity", "Capacity").req().range(0, 1000)
                .intf("booked", "Booked").req().range(0, 1000)
                .money("fee", "Delivery fee").req()
                .title("slot_label").list("slot_label", "capacity", "booked", "fee").order("slot_date, window_label").adminOnlyCreate());

        v.entity(EntityDef.catalog("coupon", "grocery_coupon", "Coupon", "Coupons", "fa-ticket")
                .text("code", "Code").req().len(30)
                .text("description", "Description").len(200)
                .intf("percent_off", "Percent off").req().range(1, 90)
                .flag("active", "Active").def("1")
                .title("code").list("code", "description", "percent_off", "active").adminOnlyCreate()
                .intro("Codes shoppers can enter in the basket."));

        v.entity(EntityDef.record("order", "grocery_order", "Order", "Orders", "fa-shopping-basket").view("cards")
                .statuses("PLACED", "PICKING", "OUT_FOR_DELIVERY", "DELIVERED", "CANCELLED")
                .ref("slot_id", "Delivery slot", "slot", "slot_label").req().where("booked < capacity")
                .money("subtotal", "Subtotal").sys()
                .money("discount", "Discount").sys()
                .text("coupon_code", "Coupon").len(30)
                .money("delivery_fee", "Delivery").sys()
                .money("total", "Total").sys()
                .text("delivery_address", "Delivery address").req().len(250).profile("address")
                .select("substitutions", "Substitutions", "ALLOW", "NONE", "CALL_ME").req().def("ALLOW")
                .area("notes", "Notes for the driver").len(300)
                .list("id", "created_at", "slot_id", "total", "status")
                .revenue("total").systemOnly()
                .action("cancel", "Cancel order", "fa-ban", "danger", "CANCELLED", "PLACED")
                .adminAction("pick", "Start picking", "fa-hand-paper-o", "info", "PICKING", "PLACED")
                .adminAction("dispatch", "Out for delivery", "fa-truck", "primary", "OUT_FOR_DELIVERY", "PICKING")
                .adminAction("deliver", "Delivered", "fa-check", "success", "DELIVERED", "OUT_FOR_DELIVERY")
                .child("order_line", "order_id", "Items"));

        v.entity(EntityDef.catalog("order_line", "grocery_order_line", "Order line", "Order lines", "fa-list")
                .ref("order_id", "Order", "order", "id").ref("product_id", "Product", "product", "name")
                .intf("qty", "Qty").money("unit_price", "Unit price").money("line_total", "Total")
                .list("product_id", "qty", "unit_price", "line_total").systemOnly().hidden());

        v.basket("product", "order", "order_line").noun("item")
                .extras("slot_id", "delivery_address", "substitutions", "notes", "coupon_code");

        v.kpi("Products", "fa-lemon-o", "SELECT COUNT(*) FROM grocery_product WHERE active = 1")
         .kpi("Slots with space", "fa-clock-o", "SELECT COUNT(*) FROM grocery_slot WHERE booked < capacity AND slot_date >= CURRENT_DATE")
         .kpi("Orders (all time)", "fa-shopping-basket", "SELECT COUNT(*) FROM grocery_order")
         .kpiMoney("Sales", "fa-money", "SELECT COALESCE(SUM(total),0) FROM grocery_order WHERE status <> 'CANCELLED'")
         .myKpi("My orders", "fa-shopping-bag", "SELECT COUNT(*) FROM grocery_order WHERE username = ?");
        return v;
    }

    @Override
    public void priceBasket(Ctx c, VerticalDef.Basket b, Map<String, Object> order, List<BasketLine> lines) {
        BigDecimal sub = BigDecimal.ZERO;
        for (BasketLine l : lines) sub = sub.add(l.lineTotal());
        long slotId = HookUtil.l(order.get("slot_id"));
        Map<String, Object> slot = HookUtil.row(c, "slot", slotId);
        if (slot == null) throw new PlatformException("Please choose a delivery slot.");
        if (sub.compareTo(BigDecimal.valueOf(25)) < 0) throw new PlatformException("The minimum order is $25.00.");
        BigDecimal discount = couponDiscount(c, order, sub);
        BigDecimal after = sub.subtract(discount);
        int taken = c.jdbc.update("UPDATE grocery_slot SET booked = booked + 1 WHERE id = ? AND booked < capacity", slotId);
        if (taken != 1) throw new PlatformException("That delivery slot has just filled up. Please pick another.");
        BigDecimal fee = after.compareTo(BigDecimal.valueOf(100)) >= 0 ? BigDecimal.ZERO : HookUtil.bd(slot.get("fee"));
        order.put("subtotal", HookUtil.round(sub));
        order.put("discount", HookUtil.round(discount));
        order.put("delivery_fee", fee);
        order.put("total", HookUtil.round(after.add(fee)));
    }

    /** Basket preview: applies the coupon but books nothing; delivery is added once a slot is chosen at checkout. */
    @Override
    public void previewBasket(Ctx c, VerticalDef.Basket b, Map<String, Object> order, List<BasketLine> lines) {
        BigDecimal sub = BigDecimal.ZERO;
        for (BasketLine l : lines) sub = sub.add(l.lineTotal());
        BigDecimal discount = couponDiscount(c, order, sub);
        order.put("subtotal", HookUtil.round(sub));
        order.put("discount", HookUtil.round(discount));
        order.put("shipping_pending", Boolean.TRUE);
        order.put("total", HookUtil.round(sub.subtract(discount)));
    }

    /** Looks the coupon_code on the order up (normalising it) and returns the discount on the subtotal; zero when none was entered. */
    private static BigDecimal couponDiscount(Ctx c, Map<String, Object> order, BigDecimal sub) {
        String code = (String) order.get("coupon_code");
        if (code == null || code.isBlank()) return BigDecimal.ZERO;
        code = code.trim().toUpperCase();
        List<Map<String, Object>> found = c.jdbc.queryForList("SELECT percent_off FROM grocery_coupon WHERE UPPER(code) = ? AND active = 1", code);
        if (found.isEmpty()) throw new PlatformException("Coupon '" + code + "' is not valid.");
        order.put("coupon_code", code);
        return HookUtil.round(sub.multiply(HookUtil.bd(found.get(0).get("percent_off"))).divide(BigDecimal.valueOf(100)));
    }

    @Override
    public void afterAction(Ctx c, EntityDef e, Map<String, Object> rec, EntityDef.Action a) {
        if ("order".equals(e.key) && "cancel".equals(a.key)) {
            HookUtil.restock(c, HookUtil.l(rec.get("id")));
            c.jdbc.update("UPDATE grocery_slot SET booked = booked - 1 WHERE id = ? AND booked > 0", rec.get("slot_id"));
        }
    }

    @Override
    public void reconcile(Ctx c) {
        c.jdbc.update("UPDATE grocery_slot SET booked = (SELECT COUNT(*) FROM grocery_order o WHERE o.slot_id = grocery_slot.id AND o.status <> 'CANCELLED')");
    }

    @Override
    public void seed(Seeder s) {
        Integer coupons = s.store.jdbc().queryForObject("SELECT COUNT(*) FROM grocery_coupon", Integer.class);
        if (coupons == null || coupons == 0) {
            s.add("coupon", "code", "FRESH10", "description", "10% off your shop", "percent_off", 10, "active", 1);
            s.add("coupon", "code", "WEEKLY5", "description", "5% off, every week", "percent_off", 5, "active", 1);
            s.add("coupon", "code", "GREEN15", "description", "15% off for new customers", "percent_off", 15, "active", 1);
            s.add("coupon", "code", "OLDSHOP5", "description", "Retired code", "percent_off", 5, "active", 0);
        }
        Object[][] p = {
            { "FV-001", "Bananas", "Fruit & Veg", "1 kg", 1.45, 1, "None" }, { "FV-002", "Organic Baby Spinach", "Fruit & Veg", "200 g", 2.20, 1, "Vegan" },
            { "FV-003", "Vine Tomatoes", "Fruit & Veg", "500 g", 2.75, 0, "Vegan" }, { "FV-004", "Gala Apples", "Fruit & Veg", "6 pack", 2.99, 0, "Vegan" },
            { "FV-005", "Avocados", "Fruit & Veg", "2 pack", 2.40, 0, "Vegan" }, { "BK-001", "Sourdough Loaf", "Bakery", "800 g", 3.60, 0, "Vegetarian" },
            { "BK-002", "Croissants", "Bakery", "4 pack", 2.80, 0, "Vegetarian" }, { "BK-003", "Gluten-Free Wraps", "Bakery", "6 pack", 3.20, 0, "Gluten free" },
            { "DY-001", "Whole Milk", "Dairy & Eggs", "2 L", 1.95, 0, "Vegetarian" }, { "DY-002", "Free-Range Eggs", "Dairy & Eggs", "12 pack", 3.40, 1, "Vegetarian" },
            { "DY-003", "Greek Yoghurt", "Dairy & Eggs", "500 g", 2.30, 0, "Vegetarian" }, { "DY-004", "Oat Drink", "Dairy & Eggs", "1 L", 1.80, 0, "Vegan" },
            { "MF-001", "Chicken Breast Fillets", "Meat & Fish", "650 g", 5.90, 0, "Halal" }, { "MF-002", "Salmon Fillets", "Meat & Fish", "2 pack", 6.50, 0, "None" },
            { "MF-003", "Beef Mince 5%", "Meat & Fish", "500 g", 4.80, 0, "Halal" }, { "PT-001", "Basmati Rice", "Pantry", "1 kg", 2.60, 0, "Vegan" },
            { "PT-002", "Spaghetti", "Pantry", "500 g", 1.10, 0, "Vegan" }, { "PT-003", "Chopped Tomatoes", "Pantry", "400 g", 0.75, 0, "Vegan" },
            { "PT-004", "Extra Virgin Olive Oil", "Pantry", "500 ml", 5.50, 1, "Vegan" }, { "FZ-001", "Garden Peas", "Frozen", "900 g", 1.90, 0, "Vegan" },
            { "FZ-002", "Margherita Pizza", "Frozen", "400 g", 3.30, 0, "Vegetarian" }, { "FZ-003", "Vanilla Ice Cream", "Frozen", "1 L", 3.80, 0, "Vegetarian" },
            { "DR-001", "Sparkling Water", "Drinks", "6 x 500 ml", 3.00, 0, "Vegan" }, { "DR-002", "Orange Juice", "Drinks", "1 L", 2.50, 0, "Vegan" },
            { "DR-003", "Ground Coffee", "Drinks", "227 g", 4.90, 1, "Vegan" }, { "HH-001", "Dishwasher Tablets", "Household", "40 pack", 6.20, 0, "None" },
            { "HH-002", "Kitchen Roll", "Household", "4 rolls", 4.10, 0, "None" }, { "HH-003", "Laundry Detergent", "Household", "1.5 L", 7.40, 0, "None" },
        };
        for (Object[] r : p) {
            s.add("product", "sku", r[0], "name", r[1], "aisle", r[2], "unit", r[3], "price", s.money((Double) r[4]), "stock", s.between(300, 3000),
                    "organic", r[5], "dietary", r[6], "description", r[1] + " - fresh stock, packed to order.", "active", 1);
        }
        String[] windows = { "08:00 - 10:00", "10:00 - 12:00", "12:00 - 14:00", "16:00 - 18:00", "18:00 - 20:00" };
        for (int d = 1; d <= 7; d++) {
            for (String w : windows) {
                s.add("slot", "slot_label", java.time.LocalDate.now().plusDays(d).getDayOfWeek().toString().substring(0, 3) + " " + w + " (+" + d + "d)",
                        "slot_date", s.day(d), "window_label", w, "capacity", s.between(40, 120), "booked", 0,
                        "fee", s.money(w.startsWith("18") || w.startsWith("16") ? 5.99 : 3.99));
            }
        }
    }

    @Override
    public void seedUser(Seeder s, String u) {
        List<Map<String, Object>> products = s.store.jdbc().queryForList("SELECT id, price FROM grocery_product WHERE active = 1");
        List<Map<String, Object>> slots = s.store.jdbc().queryForList("SELECT id, fee FROM grocery_slot WHERE booked < capacity");
        if (products.isEmpty() || slots.isEmpty()) return;
        String[] statuses = { "DELIVERED", "OUT_FOR_DELIVERY", "PICKING", "PLACED", "CANCELLED" };
        for (int i = 0; i < statuses.length; i++) {
            BigDecimal sub = BigDecimal.ZERO;
            Object[][] lines = new Object[s.between(5, 9)][];
            for (int j = 0; j < lines.length; j++) {
                Map<String, Object> p = s.pick(products);
                int qty = s.between(1, 4);
                BigDecimal price = HookUtil.bd(p.get("price"));
                lines[j] = new Object[] { p.get("id"), qty, price, price.multiply(BigDecimal.valueOf(qty)) };
                sub = sub.add((BigDecimal) lines[j][3]);
            }
            Map<String, Object> slot = s.pick(slots);
            boolean live = !"CANCELLED".equals(statuses[i]);
            if (live) s.store.jdbc().update("UPDATE grocery_slot SET booked = booked + 1 WHERE id = ? AND booked < capacity", slot.get("id"));
            BigDecimal fee = sub.compareTo(BigDecimal.valueOf(100)) >= 0 ? BigDecimal.ZERO : HookUtil.bd(slot.get("fee"));
            long oid = s.add("order", "username", u, "created_at", s.minutesAgo((i + 1) * 60 * 24 * 2), "status", statuses[i], "slot_id", slot.get("id"),
                    "subtotal", s.money(sub), "delivery_fee", fee, "total", s.money(sub.add(fee)), "delivery_address", "12 Demo Street, Sampletown", "substitutions", "ALLOW");
            for (Object[] l : lines) s.add("order_line", "order_id", oid, "product_id", l[0], "qty", l[1], "unit_price", l[2], "line_total", l[3]);
        }
    }
}
