package io.digisic.bank.platform.verticals;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import io.digisic.bank.platform.*;

/** DigiDelivery: food from local kitchens, a basket, a courier assigned by an external dispatch service and an order that moves on its own so a live tracking screen has something to show. */
@Component
public class DeliveryVertical implements VerticalModule {

    /** Old orders have no kitchen of their own: couriers on those started here (Times Square). */
    static final double START_LAT = 40.7580, START_LNG = -73.9855;

    /** The demo cities a demo owner can pretend to be in (My demo flags), as latitude and longitude of the centre. */
    static final Map<String, double[]> CITIES = Map.of(
            "new-york", new double[] { 40.7306, -73.9866 }, "london", new double[] { 51.5074, -0.1278 },
            "paris", new double[] { 48.8566, 2.3522 }, "sydney", new double[] { -33.8688, 151.2093 },
            "singapore", new double[] { 1.3521, 103.8198 });

    /** Where deliveries go when the device sends no location and no city flag is on. */
    @Value("${io.digisic.platform.delivery.default-lat:40.7306}") private double defaultLat;
    @Value("${io.digisic.platform.delivery.default-lng:-73.9866}") private double defaultLng;

    @Autowired private ExternalServices ext;
    @Autowired private DemoFlags flags;
    @Autowired private JdbcTemplate jdbc;

    private final VerticalDef def = build();

    @Override
    public VerticalDef definition() { return def; }

    private static VerticalDef build() {
        VerticalDef v = new VerticalDef("delivery", "DigiDelivery", "Food delivery", "fa-motorcycle", "#f76707", "#7a2e00")
                .look("top", "deliver", "storefront")
                .tagline("Hot food from local kitchens, tracked to your door")
                .intro("Order from local kitchens and follow the courier. A courier is assigned by an external dispatch service and the order moves from placed to delivered by itself, with the courier's position updating as it goes.")
                .highlight("Courier assigned by a dispatch service", "Live order status and courier position", "Payment through an external service", "Mobile-first with location");

        v.entity(EntityDef.catalog("product", "delivery_product", "Dish", "Menu", "fa-cutlery")
                .text("name", "Dish").req().len(120)
                .text("restaurant", "Kitchen").req().len(80)
                .select("cuisine", "Cuisine", "Italian", "Indian", "Burgers", "Sushi", "Mexican", "Thai", "Healthy", "Dessert").req()
                .money("price", "Price").req()
                .intf("stock", "Portions left").req().range(0, 10000)
                .intf("prep_min", "Prep time (min)").req().range(1, 90).def("15")
                .flag("veg", "Vegetarian")
                .area("description", "Description").len(300).hide()
                .flag("active", "Available").def("1")
                .grid().title("name").subtitle("restaurant").badge("cuisine").price("price")
                .search("name", "restaurant", "description").facets("cuisine", "restaurant")
                .list("name", "restaurant", "cuisine", "price", "stock", "veg").order("restaurant, name"));

        v.entity(EntityDef.record("order", "delivery_order", "Order", "Orders", "fa-motorcycle").view("tickets")
                .statuses("PLACED", "PREPARING", "OUT_FOR_DELIVERY", "DELIVERED", "CANCELLED")
                .money("subtotal", "Food").sys()
                .money("delivery_fee", "Delivery").sys()
                .money("tip", "Tip").range(0, 100)
                .money("total", "Total").sys()
                .text("delivery_address", "Delivery address").req().len(250).profile("address")
                .area("notes", "Note for the courier").len(300)
                .dec("dest_lat", "Delivery latitude (optional)")
                .dec("dest_lng", "Delivery longitude (optional)")
                .text("courier", "Courier").sys().len(40)
                .intf("eta_min", "Estimated minutes").sys()
                .dec("kitchen_lat", "Kitchen latitude").sys()
                .dec("kitchen_lng", "Kitchen longitude").sys()
                .text("kitchen_name", "Kitchen").sys().len(80)
                .dec("courier_lat", "Courier latitude").sys()
                .dec("courier_lng", "Courier longitude").sys()
                .text("auth_code", "Payment authorisation").sys().len(30)
                .intf("live", "Auto-progress").sys()
                .list("id", "created_at", "total", "courier", "eta_min", "status")
                .revenue("total").systemOnly()
                .action("cancel", "Cancel order", "fa-ban", "danger", "CANCELLED", "PLACED")
                .adminAction("prepare", "Start preparing", "fa-fire", "info", "PREPARING", "PLACED")
                .adminAction("dispatch", "Out for delivery", "fa-motorcycle", "primary", "OUT_FOR_DELIVERY", "PREPARING")
                .adminAction("deliver", "Delivered", "fa-check", "success", "DELIVERED", "OUT_FOR_DELIVERY")
                .child("order_line", "order_id", "Items"));

        v.entity(EntityDef.catalog("order_line", "delivery_order_line", "Order line", "Order lines", "fa-list")
                .ref("order_id", "Order", "order", "id").ref("product_id", "Dish", "product", "name")
                .intf("qty", "Qty").money("unit_price", "Unit price").money("line_total", "Total")
                .list("product_id", "qty", "unit_price", "line_total").systemOnly().hidden());

        v.basket("product", "order", "order_line").noun("dish")
                .extras("delivery_address", "notes", "tip", "dest_lat", "dest_lng");

        v.kpi("Dishes on the menu", "fa-cutlery", "SELECT COUNT(*) FROM delivery_product WHERE active = 1")
         .kpi("Orders on the way", "fa-motorcycle", "SELECT COUNT(*) FROM delivery_order WHERE status IN ('PLACED','PREPARING','OUT_FOR_DELIVERY')")
         .kpi("Delivered", "fa-check", "SELECT COUNT(*) FROM delivery_order WHERE status = 'DELIVERED'")
         .kpiMoney("Sales", "fa-money", "SELECT COALESCE(SUM(total),0) FROM delivery_order WHERE status <> 'CANCELLED'")
         .myKpi("My orders", "fa-shopping-bag", "SELECT COUNT(*) FROM delivery_order WHERE username = ?");
        return v;
    }

    @Override
    public void priceBasket(Ctx c, VerticalDef.Basket b, Map<String, Object> order, List<BasketLine> lines) {
        flags.failIf(c.username, "delivery", "dish-unavailable", "Sorry, one of the dishes in your order is no longer available.");
        BigDecimal sub = BigDecimal.ZERO;
        for (BasketLine l : lines) sub = sub.add(l.lineTotal());
        if (sub.compareTo(BigDecimal.valueOf(8)) < 0) throw new PlatformException("The minimum order is $8.00.");
        BigDecimal fee = sub.compareTo(BigDecimal.valueOf(40)) >= 0 ? BigDecimal.ZERO : new BigDecimal("2.99");
        BigDecimal tip = order.get("tip") == null ? BigDecimal.ZERO : HookUtil.bd(order.get("tip"));
        BigDecimal total = HookUtil.round(sub.add(fee).add(tip));
        order.put("subtotal", HookUtil.round(sub));
        order.put("delivery_fee", fee);
        order.put("tip", tip);
        order.put("total", total);
        String ref = "DLV-" + c.username + "-" + System.currentTimeMillis();
        // Both external calls happen inside the checkout transaction, so a failure leaves no order and no stock taken.
        order.put("auth_code", ext.authorizePayment("delivery", ref, total, c.username));
        Map<String, Object> d = ext.assignCourier("delivery", ref, String.valueOf(order.get("delivery_address")), c.username);
        order.put("courier", String.valueOf(d.getOrDefault("courier", "Maya")));
        // Where the food is going: a demo city flag wins, then the device location, then the server's default city.
        double[] dest = null;
        for (Map.Entry<String, double[]> city : CITIES.entrySet())
            if (flags.isOn(c.username, "delivery", "location-" + city.getKey())) { dest = jitter(city.getValue()[0], city.getValue()[1]); break; }
        if (dest == null && order.get("dest_lat") != null && order.get("dest_lng") != null)
            dest = new double[] { HookUtil.bd(order.get("dest_lat")).doubleValue(), HookUtil.bd(order.get("dest_lng")).doubleValue() };
        if (dest == null) dest = jitter(defaultLat, defaultLng);
        order.put("dest_lat", coord(dest[0]));
        order.put("dest_lng", coord(dest[1]));
        // The kitchen is a short, fixed distance from the customer, different for each restaurant, so the demo is local anywhere.
        String restaurant = kitchenOf(lines);
        double[] k = placeKitchen(dest[0], dest[1], restaurant);
        double km = distanceKm(k[0], k[1], dest[0], dest[1]);
        order.put("kitchen_lat", coord(k[0]));
        order.put("kitchen_lng", coord(k[1]));
        order.put("kitchen_name", restaurant);
        int eta = 8 + (int) Math.round(km * 4);
        if (flags.isOn(c.username, "delivery", "courier-late")) eta += 25;
        order.put("eta_min", eta);
        order.put("courier_lat", coord(k[0]));
        order.put("courier_lng", coord(k[1]));
        order.put("live", 1);
    }

    private static BigDecimal coord(double v) { return new BigDecimal(String.format(java.util.Locale.US, "%.6f", v)); }

    /** A point within about 1 km of the city centre, so each order lands somewhere a little different. */
    private static double[] jitter(double lat, double lng) {
        return new double[] { lat + (Math.random() - .5) * .016, lng + (Math.random() - .5) * .016 };
    }

    /** The restaurant of the first dish in the basket. */
    private String kitchenOf(List<BasketLine> lines) {
        try {
            if (!lines.isEmpty()) {
                List<String> r = jdbc.queryForList("SELECT restaurant FROM delivery_product WHERE id = ?", String.class, lines.get(0).productId);
                if (!r.isEmpty() && r.get(0) != null) return r.get(0);
            }
        } catch (Exception ignore) { /* fall through to a generic kitchen */ }
        return "Local Kitchen";
    }

    /** 1.5 to 3.0 km from the customer, in a direction fixed by the restaurant's name. */
    static double[] placeKitchen(double lat, double lng, String restaurant) {
        int h = Math.abs(restaurant.hashCode() % 100000);
        double bearing = Math.toRadians(h % 360);
        double km = 1.5 + ((h / 360) % 16) / 10.0;
        double dLat = km * Math.cos(bearing) / 111.0;
        double dLng = km * Math.sin(bearing) / (111.32 * Math.max(.2, Math.cos(Math.toRadians(lat))));
        return new double[] { lat + dLat, lng + dLng };
    }

    static double distanceKm(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1), dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2) + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 6371 * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    @Override
    public void previewBasket(Ctx c, VerticalDef.Basket b, Map<String, Object> order, List<BasketLine> lines) {
        BigDecimal sub = BigDecimal.ZERO;
        for (BasketLine l : lines) sub = sub.add(l.lineTotal());
        BigDecimal fee = sub.compareTo(BigDecimal.valueOf(40)) >= 0 ? BigDecimal.ZERO : new BigDecimal("2.99");
        order.put("subtotal", HookUtil.round(sub));
        order.put("delivery_fee", fee);
        order.put("shipping", fee);
        order.put("total", HookUtil.round(sub.add(fee)));
    }

    @Override
    public void afterAction(Ctx c, EntityDef e, Map<String, Object> rec, EntityDef.Action a) {
        if ("order".equals(e.key) && "cancel".equals(a.key)) {
            HookUtil.restock(c, HookUtil.l(rec.get("id")));
            ext.refundPayment("delivery", "DLV-" + rec.get("id"), HookUtil.bd(rec.get("total")), String.valueOf(rec.get("username")));
        }
    }

    /** Moves live orders along by their age, so a tracking screen sees the status change and the courier move. */
    @Scheduled(fixedDelay = 8000, initialDelay = 30000)
    public void progress() {
        try {
            List<Map<String, Object>> rows = jdbc.queryForList("SELECT id, created_at, status, dest_lat, dest_lng, kitchen_lat, kitchen_lng, eta_min FROM delivery_order WHERE live = 1 AND status IN ('PLACED','PREPARING','OUT_FOR_DELIVERY')");
            long now = System.currentTimeMillis();
            for (Map<String, Object> r : rows) {
                long age = (now - ((Timestamp) r.get("created_at")).getTime()) / 1000;
                String status = age < 20 ? "PLACED" : age < 70 ? "PREPARING" : age < 200 ? "OUT_FOR_DELIVERY" : "DELIVERED";
                double p = age < 70 ? 0 : Math.min(1, (age - 70) / 130.0);
                double dl = r.get("dest_lat") == null ? START_LAT : ((Number) r.get("dest_lat")).doubleValue();
                double dg = r.get("dest_lng") == null ? START_LNG : ((Number) r.get("dest_lng")).doubleValue();
                double sl = r.get("kitchen_lat") == null ? START_LAT : ((Number) r.get("kitchen_lat")).doubleValue();
                double sg = r.get("kitchen_lng") == null ? START_LNG : ((Number) r.get("kitchen_lng")).doubleValue();
                double lat = sl + (dl - sl) * p, lng = sg + (dg - sg) * p;
                int eta = status.equals("DELIVERED") ? 0 : Math.max(1, (int) Math.round(((Number) r.get("eta_min")).doubleValue() * (1 - p * .9)));
                jdbc.update("UPDATE delivery_order SET status = ?, courier_lat = ?, courier_lng = ?, eta_min = ?, live = ? WHERE id = ? AND status <> 'CANCELLED'",
                        status, new BigDecimal(String.format("%.6f", lat)), new BigDecimal(String.format("%.6f", lng)), eta, status.equals("DELIVERED") ? 0 : 1, r.get("id"));
            }
        } catch (Exception ignore) { /* the tables may not exist yet during start-up */ }
    }

    @Override
    public void seed(Seeder s) {
        Object[][] p = {
            { "Margherita Pizza", "Napoli Corner", "Italian", 11.50, 1 }, { "Spaghetti Carbonara", "Napoli Corner", "Italian", 12.90, 0 },
            { "Tiramisu", "Napoli Corner", "Dessert", 5.90, 1 }, { "Chicken Tikka Masala", "Spice Route", "Indian", 13.50, 0 },
            { "Paneer Butter Masala", "Spice Route", "Indian", 12.50, 1 }, { "Garlic Naan", "Spice Route", "Indian", 3.20, 1 },
            { "Classic Cheeseburger", "Smash Shack", "Burgers", 10.90, 0 }, { "Veggie Burger", "Smash Shack", "Burgers", 10.50, 1 },
            { "Loaded Fries", "Smash Shack", "Burgers", 5.50, 1 }, { "Salmon Nigiri (8)", "Kobe Kitchen", "Sushi", 14.50, 0 },
            { "Veggie Maki (8)", "Kobe Kitchen", "Sushi", 9.90, 1 }, { "Chicken Burrito", "Taco Loco", "Mexican", 10.50, 0 },
            { "Bean Quesadilla", "Taco Loco", "Mexican", 8.90, 1 }, { "Pad Thai", "Bangkok Bowl", "Thai", 12.00, 1 },
            { "Green Curry", "Bangkok Bowl", "Thai", 12.80, 0 }, { "Quinoa Power Bowl", "Green Plate", "Healthy", 11.20, 1 },
            { "Chicken Caesar Salad", "Green Plate", "Healthy", 10.80, 0 }, { "Chocolate Brownie", "Green Plate", "Dessert", 4.50, 1 },
        };
        for (Object[] r : p)
            s.add("product", "name", r[0], "restaurant", r[1], "cuisine", r[2], "price", s.money((Double) r[3]), "stock", s.between(200, 900), "prep_min", s.between(8, 25),
                    "veg", r[4], "description", r[0] + " from " + r[1] + ", cooked to order.", "active", 1);
    }

    @Override
    public void seedUser(Seeder s, String u) {
        List<Map<String, Object>> products = s.store.jdbc().queryForList("SELECT id, price FROM delivery_product WHERE active = 1");
        if (products.isEmpty()) return;
        String[] statuses = { "DELIVERED", "DELIVERED", "CANCELLED" };
        for (int i = 0; i < statuses.length; i++) {
            Map<String, Object> pr = s.pick(products);
            int qty = s.between(1, 3);
            BigDecimal price = HookUtil.bd(pr.get("price")), sub = price.multiply(BigDecimal.valueOf(qty));
            long oid = s.add("order", "username", u, "created_at", s.minutesAgo((i + 1) * 60 * 24 * 2), "status", statuses[i], "subtotal", s.money(sub), "delivery_fee", new BigDecimal("2.99"),
                    "tip", new BigDecimal("2.00"), "total", s.money(sub.add(new BigDecimal("4.99"))), "delivery_address", "12 Demo Street, Sampletown", "courier", "Maya", "eta_min", 0, "live", 0);
            s.add("order_line", "order_id", oid, "product_id", pr.get("id"), "qty", qty, "unit_price", price, "line_total", s.money(sub));
        }
    }
}
