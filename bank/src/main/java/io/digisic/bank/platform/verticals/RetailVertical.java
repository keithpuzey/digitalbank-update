package io.digisic.bank.platform.verticals;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import io.digisic.bank.platform.*;

/** DigiShop: product catalogue, basket and checkout with coupons, order lifecycle, returns and reviews. */
@Component
public class RetailVertical implements VerticalModule {

    @org.springframework.beans.factory.annotation.Autowired private ExternalServices ext;
    @org.springframework.beans.factory.annotation.Autowired private DemoFlags flags;

    private final VerticalDef def = build();

    @Override
    public VerticalDef definition() { return def; }

    private static VerticalDef build() {
        VerticalDef v = new VerticalDef("retail", "DigiShop", "Retail", "fa-shopping-bag", "#e4572e", "#8f2a12")
                .look("top", "shop", "storefront")
                .tagline("Browse, basket, checkout, returns and reviews")
                .intro("An online store with a stocked catalogue, a session basket, coupon codes, order tracking and product reviews.")
                .highlight("Catalogue search & filters", "Basket & coupon checkout", "Order lifecycle & returns", "Reviews & ratings");

        v.entity(EntityDef.catalog("product", "retail_product", "Product", "Products", "fa-tag")
                .text("sku", "SKU").req().len(40)
                .text("name", "Name").req().len(160)
                .select("category", "Category", "Electronics", "Home", "Fashion", "Sports", "Beauty", "Toys", "Books").req()
                .text("brand", "Brand").len(60)
                .area("description", "Description").len(1000).hide()
                .money("price", "Price").req()
                .intf("stock", "In stock").req().range(0, 100000)
                .dec("rating", "Rating").sys()
                .flag("active", "Available").def("1")
                .grid().title("name").subtitle("brand").badge("category").price("price")
                .search("name", "sku", "brand", "description").facets("category")
                .list("sku", "name", "category", "price", "stock")
                .child("review", "product_id", "Customer reviews")
                .cta("Write a review", "fa-star", "review", "product_id")
                .order("name"));

        v.entity(EntityDef.catalog("coupon", "retail_coupon", "Coupon", "Coupons", "fa-ticket")
                .text("code", "Code").req().len(30)
                .text("description", "Description").len(200)
                .intf("percent_off", "Percent off").req().range(1, 90)
                .flag("active", "Active").def("1")
                .title("code").list("code", "description", "percent_off", "active").adminOnlyCreate()
                .intro("Codes shoppers can enter at checkout."));

        v.entity(EntityDef.record("order", "retail_order", "Order", "Orders", "fa-shopping-cart").view("cards")
                .statuses("PLACED", "PAID", "SHIPPED", "DELIVERED", "CANCELLED", "RETURNED")
                .money("subtotal", "Subtotal").sys()
                .money("discount", "Discount").sys()
                .money("shipping", "Shipping").sys()
                .money("total", "Total").sys()
                .text("coupon_code", "Coupon").len(30)
                .text("ship_name", "Ship to").req().profile("fullName")
                .text("ship_address", "Address").req().len(250).profile("address")
                .select("payment_method", "Payment method", "Card", "PayPal", "Bank transfer", "Gift card").req()
                .list("id", "created_at", "total", "payment_method", "status")
                .revenue("total").systemOnly()
                .action("pay", "Pay now", "fa-credit-card", "primary", "PAID", "PLACED")
                .action("cancel", "Cancel order", "fa-ban", "danger", "CANCELLED", "PLACED", "PAID")
                .action("return", "Return order", "fa-undo", "warning", "RETURNED", "DELIVERED")
                .adminAction("ship", "Mark shipped", "fa-truck", "info", "SHIPPED", "PAID")
                .adminAction("deliver", "Mark delivered", "fa-check", "success", "DELIVERED", "SHIPPED")
                .child("order_line", "order_id", "Items"));

        v.entity(EntityDef.catalog("order_line", "retail_order_line", "Order line", "Order lines", "fa-list")
                .ref("order_id", "Order", "order", "id").ref("product_id", "Product", "product", "name")
                .intf("qty", "Qty").money("unit_price", "Unit price").money("line_total", "Total")
                .list("product_id", "qty", "unit_price", "line_total").systemOnly().hidden());

        v.entity(EntityDef.record("review", "retail_review", "Review", "Reviews", "fa-star").view("cards")
                .ref("product_id", "Product", "product", "name").req()
                .intf("rating", "Rating (1-5)").req().range(1, 5).def("5")
                .text("review_title", "Title").len(120)
                .area("review_text", "Your review").len(1000)
                .list("product_id", "rating", "review_title", "username", "created_at")
                .createLabel("Write a review"));

        VerticalDef.Basket b = v.basket("product", "order", "order_line").noun("product");
        b.extras("ship_name", "ship_address", "payment_method", "coupon_code");

        v.kpi("Products", "fa-tag", "SELECT COUNT(*) FROM retail_product WHERE active = 1")
         .kpi("Orders (all time)", "fa-shopping-cart", "SELECT COUNT(*) FROM retail_order")
         .kpiMoney("Revenue", "fa-money", "SELECT COALESCE(SUM(total),0) FROM retail_order WHERE status NOT IN ('CANCELLED','RETURNED')")
         .myKpi("My orders", "fa-shopping-bag", "SELECT COUNT(*) FROM retail_order WHERE username = ?")
         .myKpiMoney("My spend", "fa-credit-card", "SELECT COALESCE(SUM(total),0) FROM retail_order WHERE username = ? AND status NOT IN ('CANCELLED','RETURNED')");
        return v;
    }

    @Override
    public void priceBasket(Ctx c, VerticalDef.Basket b, Map<String, Object> order, List<BasketLine> lines) {
        flags.failIf(c.username, "retail", "out-of-stock", "Sorry, one of the items in your basket has just sold out.");
        BigDecimal sub = BigDecimal.ZERO;
        for (BasketLine l : lines) sub = sub.add(l.lineTotal());
        BigDecimal discount = BigDecimal.ZERO;
        String code = (String) order.get("coupon_code");
        if (code != null && !code.isBlank()) {
            code = code.trim().toUpperCase();
            List<Map<String, Object>> found = c.jdbc.queryForList("SELECT percent_off FROM retail_coupon WHERE UPPER(code) = ? AND active = 1", code);
            if (found.isEmpty()) throw new PlatformException("Coupon '" + code + "' is not valid.");
            discount = HookUtil.round(sub.multiply(HookUtil.bd(found.get(0).get("percent_off"))).divide(BigDecimal.valueOf(100)));
            order.put("coupon_code", code);
        }
        BigDecimal after = sub.subtract(discount);
        BigDecimal shipping = after.compareTo(BigDecimal.valueOf(75)) >= 0 ? BigDecimal.ZERO : new BigDecimal("5.99");
        order.put("subtotal", HookUtil.round(sub));
        order.put("discount", HookUtil.round(discount));
        order.put("shipping", shipping);
        order.put("total", HookUtil.round(after.add(shipping)));
    }

    @Override
    public void afterCreate(Ctx c, EntityDef e, long id, Map<String, Object> values) {
        if ("review".equals(e.key)) {
            c.jdbc.update("UPDATE retail_product SET rating = (SELECT AVG(CAST(rating AS DECIMAL(5,2))) FROM retail_review WHERE product_id = ?) WHERE id = ?",
                    values.get("product_id"), values.get("product_id"));
        }
    }

    /** Paying an order goes through the external payment service, which can decline or be unavailable. */
    @Override
    public void beforeAction(Ctx c, EntityDef e, Map<String, Object> rec, EntityDef.Action a, Map<String, Object> sets) {
        if ("order".equals(e.key) && "pay".equals(a.key))
            ext.authorizePayment("retail", "SHOP-" + rec.get("id"), HookUtil.bd(rec.get("total")), String.valueOf(rec.get("username")));
    }

    @Override
    public void afterAction(Ctx c, EntityDef e, Map<String, Object> rec, EntityDef.Action a) {
        if ("order".equals(e.key) && ("cancel".equals(a.key) || "return".equals(a.key))) HookUtil.restock(c, HookUtil.l(rec.get("id")));
    }

    // --------------------------------------------------------------- demo data

    @Override
    public void seed(Seeder s) {
        Object[][] p = {
            { "EL-1001", "Wireless Noise-Cancelling Headphones", "Electronics", "Sonara", 149.99, 800 },
            { "EL-1002", "4K Action Camera", "Electronics", "Voyager", 199.00, 450 },
            { "EL-1003", "Smart Fitness Watch", "Electronics", "PulseOne", 129.50, 600 },
            { "EL-1004", "Portable Bluetooth Speaker", "Electronics", "Sonara", 59.99, 1200 },
            { "EL-1005", "USB-C Fast Charger 65W", "Electronics", "Voltix", 34.99, 2500 },
            { "HM-2001", "Espresso Machine Pro", "Home", "Brewmaster", 289.00, 300 },
            { "HM-2002", "Robot Vacuum Cleaner", "Home", "CleanBot", 249.00, 350 },
            { "HM-2003", "Cast Iron Dutch Oven", "Home", "Hearth", 79.00, 700 },
            { "HM-2004", "Memory Foam Pillow (2 pack)", "Home", "Dreamwell", 44.95, 1500 },
            { "HM-2005", "LED Desk Lamp", "Home", "Lumio", 27.50, 1800 },
            { "FS-3001", "Merino Wool Sweater", "Fashion", "Northfold", 89.00, 900 },
            { "FS-3002", "Waterproof Hiking Jacket", "Fashion", "Summit & Co", 139.00, 650 },
            { "FS-3003", "Classic Leather Belt", "Fashion", "Northfold", 38.00, 1100 },
            { "FS-3004", "Running Sneakers", "Fashion", "Stride", 99.95, 1400 },
            { "SP-4001", "Yoga Mat Premium", "Sports", "Flexa", 42.00, 1600 },
            { "SP-4002", "Adjustable Dumbbell Set", "Sports", "IronCore", 179.00, 280 },
            { "SP-4003", "Carbon Fibre Road Bike Helmet", "Sports", "Summit & Co", 119.00, 500 },
            { "BT-5001", "Vitamin C Serum", "Beauty", "Glowlab", 28.00, 2000 },
            { "BT-5002", "Electric Toothbrush", "Beauty", "Brightly", 69.00, 1300 },
            { "TY-6001", "Building Blocks Castle Set", "Toys", "BrickWorld", 54.99, 900 },
            { "TY-6002", "Remote Control Stunt Car", "Toys", "Zoomies", 39.99, 1000 },
            { "BK-7001", "The Pragmatic Programmer", "Books", "Pages", 32.00, 3000 },
            { "BK-7002", "Cooking Without Recipes", "Books", "Pages", 24.00, 2200 },
            { "BK-7003", "Atlas of the Night Sky", "Books", "Pages", 29.99, 1700 },
        };
        for (Object[] r : p) {
            s.add("product", "sku", r[0], "name", r[1], "category", r[2], "brand", r[3],
                    "description", r[1] + " by " + r[3] + ". Well reviewed, ships within 24 hours.",
                    "price", s.money((Double) r[4]), "stock", r[5], "rating", s.money(3.6 + s.rnd.nextDouble() * 1.4), "active", 1);
        }
        s.add("coupon", "code", "WELCOME10", "description", "10% off your order", "percent_off", 10, "active", 1);
        s.add("coupon", "code", "SPRING20", "description", "20% spring sale", "percent_off", 20, "active", 1);
        s.add("coupon", "code", "VIP30", "description", "30% for VIP customers", "percent_off", 30, "active", 1);
        s.add("coupon", "code", "EXPIRED5", "description", "Retired code", "percent_off", 5, "active", 0);
    }

    @Override
    public void seedUser(Seeder s, String u) {
        List<Map<String, Object>> products = s.store.jdbc().queryForList("SELECT id, price FROM retail_product WHERE active = 1");
        if (products.isEmpty()) return;
        String[] statuses = { "DELIVERED", "SHIPPED", "PAID", "PLACED", "CANCELLED" };
        for (int i = 0; i < statuses.length; i++) {
            BigDecimal sub = BigDecimal.ZERO;
            Object[][] lines = new Object[s.between(1, 3)][];
            for (int j = 0; j < lines.length; j++) {
                Map<String, Object> p = s.pick(products);
                int qty = s.between(1, 3);
                BigDecimal price = HookUtil.bd(p.get("price"));
                lines[j] = new Object[] { p.get("id"), qty, price, price.multiply(BigDecimal.valueOf(qty)) };
                sub = sub.add((BigDecimal) lines[j][3]);
            }
            BigDecimal ship = sub.compareTo(BigDecimal.valueOf(75)) >= 0 ? BigDecimal.ZERO : new BigDecimal("5.99");
            long orderId = s.add("order", "username", u, "created_at", s.minutesAgo((i + 1) * 60 * 24 * 3), "status", statuses[i],
                    "subtotal", s.money(sub), "discount", BigDecimal.ZERO.setScale(2), "shipping", ship, "total", s.money(sub.add(ship)),
                    "ship_name", u, "ship_address", "12 Demo Street, Sampletown", "payment_method", s.pick(List.of("Card", "PayPal")));
            for (Object[] l : lines) s.add("order_line", "order_id", orderId, "product_id", l[0], "qty", l[1], "unit_price", l[2], "line_total", l[3]);
        }
        Map<String, Object> p = s.pick(products);
        s.add("review", "username", u, "created_at", s.minutesAgo(60 * 24), "product_id", p.get("id"), "rating", 5,
                "review_title", "Great purchase", "review_text", "Arrived quickly and exactly as described.");
    }
}
