package io.digisic.bank.platform;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.servlet.http.HttpSession;

/** Session basket and checkout for the retail-style verticals (retail, grocery). */
@Service
public class BasketService {

    public static class View {
        public final List<Map<String, Object>> lines = new ArrayList<>();
        public BigDecimal subtotal = BigDecimal.ZERO;
        public int items;
        /** Coupon preview (only for verticals with a coupon_code field): filled in by quote(). */
        public String coupon;
        public boolean quoted, shippingPending;
        public boolean isShippingPending() { return shippingPending; }
        public BigDecimal discount = BigDecimal.ZERO, shipping = BigDecimal.ZERO, total = BigDecimal.ZERO;
        public String getCoupon() { return coupon; }
        public boolean isQuoted() { return quoted; }
        public BigDecimal getDiscount() { return discount; }
        public BigDecimal getShipping() { return shipping; }
        public BigDecimal getTotal() { return total; }
        public List<Map<String, Object>> getLines() { return lines; }
        public BigDecimal getSubtotal() { return subtotal; }
        public int getItems() { return items; }
    }

    private final VerticalRegistry registry;
    private final EntityStore store;
    private final UsageService usage;

    public BasketService(VerticalRegistry registry, EntityStore store, UsageService usage) {
        this.registry = registry;
        this.store = store;
        this.usage = usage;
    }

    @SuppressWarnings("unchecked")
    public Map<Long, Integer> cart(HttpSession session, String vk) {
        String name = "basket:" + vk;
        Object o = session.getAttribute(name);
        if (o == null) { o = new LinkedHashMap<Long, Integer>(); session.setAttribute(name, o); }
        return (Map<Long, Integer>) o;
    }

    public int count(HttpSession session, String vk) {
        if (session == null) return 0;
        Object o = session.getAttribute("basket:" + vk);
        if (!(o instanceof Map<?, ?> m)) return 0;
        int n = 0;
        for (Object q : m.values()) n += (Integer) q;
        return n;
    }

    public void add(HttpSession session, String vk, long productId, int qty) {
        VerticalDef v = registry.get(vk);
        if (v == null || !v.hasBasket()) throw new PlatformException("No basket here.", 404);
        EntityDef cat = v.entity(v.basket.catalogEntity);
        Map<String, Object> p = store.find(cat, productId);
        if (p == null || !isActive(p)) throw new PlatformException("That " + v.basket.itemNoun + " is not available.");
        if (qty < 1 || qty > 99) throw new PlatformException("Quantity must be between 1 and 99.");
        Map<Long, Integer> cart = cart(session, vk);
        int next = cart.getOrDefault(productId, 0) + qty;
        int stock = ((Number) p.get(v.basket.stockColumn)).intValue();
        if (next > stock) throw new PlatformException("Only " + stock + " left of " + p.get(v.basket.nameColumn) + ".");
        cart.put(productId, next);
    }

    public void set(HttpSession session, String vk, long productId, int qty) {
        Map<Long, Integer> cart = cart(session, vk);
        if (qty <= 0) cart.remove(productId); else cart.put(productId, Math.min(qty, 99));
    }

    public View view(HttpSession session, String vk) {
        VerticalDef v = registry.get(vk);
        EntityDef cat = v.entity(v.basket.catalogEntity);
        View view = new View();
        for (Map.Entry<Long, Integer> en : new LinkedHashMap<>(cart(session, vk)).entrySet()) {
            Map<String, Object> p = store.find(cat, en.getKey());
            if (p == null) { cart(session, vk).remove(en.getKey()); continue; }
            BigDecimal price = (BigDecimal) p.get(v.basket.priceColumn);
            BigDecimal total = price.multiply(BigDecimal.valueOf(en.getValue()));
            Map<String, Object> line = new LinkedHashMap<>();
            for (Map.Entry<String, Object> pe : p.entrySet()) line.put(pe.getKey().toLowerCase(), pe.getValue());
            line.put("qty", en.getValue());
            line.put("line_total", total);
            view.lines.add(line);
            view.subtotal = view.subtotal.add(total);
            view.items += en.getValue();
        }
        return view;
    }

    // ------------------------------------------------------------ coupon preview

    public boolean supportsCoupon(VerticalDef v) {
        return v != null && v.hasBasket() && v.basket.extraColumns.contains("coupon_code");
    }

    public String coupon(HttpSession session, String vk) {
        Object o = session.getAttribute("basketCoupon:" + vk);
        return o == null ? null : o.toString();
    }

    public void removeCoupon(HttpSession session, String vk) { session.removeAttribute("basketCoupon:" + vk); }

    /** Validates the code against the current basket (nothing is saved or charged) and remembers it for this basket. Returns the normalised code. */
    public String applyCoupon(HttpSession session, String vk, String code, String username, boolean admin) {
        VerticalDef v = registry.get(vk);
        if (!supportsCoupon(v)) throw new PlatformException("Coupons are not available here.", 404);
        if (code == null || code.isBlank()) throw new PlatformException("Enter a coupon code.");
        if (cart(session, vk).isEmpty()) throw new PlatformException("Add something to your basket before applying a coupon.");
        View probe = view(session, vk);
        priceFor(vk, probe, code.trim(), username, admin);      // throws "Coupon 'X' is not valid." for unknown / retired codes
        session.setAttribute("basketCoupon:" + vk, probe.coupon);
        return probe.coupon;
    }

    /** The basket with the applied coupon's discount, shipping and total worked out, without placing an order. */
    public View quote(HttpSession session, String vk, String username, boolean admin) {
        View view = view(session, vk);
        VerticalDef v = registry.get(vk);
        if (!supportsCoupon(v) || view.lines.isEmpty()) return view;
        String code = coupon(session, vk);
        try {
            priceFor(vk, view, code, username, admin);
        } catch (PlatformException ex) {
            if (code != null) { removeCoupon(session, vk); view.coupon = null; }   // retired since it was applied
            priceFor(vk, view, null, username, admin);
        }
        return view;
    }

    private void priceFor(String vk, View view, String code, String username, boolean admin) {
        VerticalModule m = registry.module(vk);
        VerticalDef v = m.definition();
        List<BasketLine> lines = new ArrayList<>();
        for (Map<String, Object> l : view.lines)
            lines.add(new BasketLine(((Number) l.get("id")).longValue(), String.valueOf(l.get(v.basket.nameColumn)),
                    ((Number) l.get("qty")).intValue(), (BigDecimal) l.get(v.basket.priceColumn)));
        Map<String, Object> order = new LinkedHashMap<>();
        order.put("coupon_code", code);
        m.previewBasket(new Ctx(username, admin, store, v), v.basket, order, lines);
        view.shippingPending = Boolean.TRUE.equals(order.get("shipping_pending"));
        view.coupon = code == null || code.isBlank() ? null : String.valueOf(order.get("coupon_code"));
        view.discount = (BigDecimal) order.getOrDefault("discount", BigDecimal.ZERO);
        view.shipping = (BigDecimal) order.getOrDefault("shipping", BigDecimal.ZERO);
        view.total = (BigDecimal) order.get(v.basket.totalColumn);
        view.quoted = true;
    }

    private boolean isActive(Map<String, Object> p) {
        Object a = p.get("active");
        return a == null || ((Number) a).intValue() == 1;
    }

    @Transactional
    public long checkout(HttpSession session, String vk, Map<String, String> params, String username, boolean admin) {
        Map<Long, Integer> cart = cart(session, vk);
        VerticalDef v = registry.get(vk);
        if (supportsCoupon(v) && coupon(session, vk) != null && (params.get("coupon_code") == null || params.get("coupon_code").isBlank())) {
            params = new LinkedHashMap<>(params);
            params.put("coupon_code", coupon(session, vk));         // the coupon applied in the basket
        }
        long id = checkoutCart(vk, cart, params, username, admin);
        cart.clear();
        removeCoupon(session, vk);
        return id;
    }

    /** Checkout of an explicit set of items (productId -> quantity), used directly by the REST API. */
    @Transactional
    public long checkoutCart(String vk, Map<Long, Integer> cart, Map<String, String> params, String username, boolean admin) {
        VerticalModule m = registry.module(vk);
        VerticalDef v = m == null ? null : m.definition();
        if (v == null || !v.hasBasket()) throw new PlatformException("No basket here.", 404);
        VerticalDef.Basket b = v.basket;
        if (cart.isEmpty()) throw new PlatformException("Your basket is empty.");
        EntityDef cat = v.entity(b.catalogEntity), orderE = v.entity(b.orderEntity), lineE = v.entity(b.lineEntity);
        Ctx c = new Ctx(username, admin, store, v);

        List<BasketLine> lines = new ArrayList<>();
        for (Map.Entry<Long, Integer> en : cart.entrySet()) {
            Map<String, Object> p = store.find(cat, en.getKey());
            if (p == null || !isActive(p)) throw new PlatformException("An item in your basket is no longer available.");
            int stock = ((Number) p.get(b.stockColumn)).intValue();
            if (en.getValue() > stock) throw new PlatformException("Only " + stock + " left of " + p.get(b.nameColumn) + ".");
            lines.add(new BasketLine(en.getKey(), String.valueOf(p.get(b.nameColumn)), en.getValue(), (BigDecimal) p.get(b.priceColumn)));
        }

        Map<String, Object> order = new LinkedHashMap<>();
        for (String col : b.extraColumns) {
            EntityDef.Field f = orderE.field(col);
            Object val = EntityStore.coerce(f, params.get(f.column));
            if (val == null && f.def != null) val = EntityStore.coerce(f, f.def);
            if (val == null && f.required) throw new PlatformException(f.label + " is required.");
            if (val instanceof String s && s.length() > f.maxLen) throw new PlatformException(f.label + " is too long.");
            if (val instanceof String s && f.type == EntityDef.Type.SELECT && !f.options.contains(s))
                throw new PlatformException(f.label + " must be one of: " + String.join(", ", f.options) + ".");
            order.put(f.column, val);
        }
        m.priceBasket(c, b, order, lines);
        order.put("username", username);
        long orderId = store.insert(orderE, order);

        for (BasketLine l : lines) {
            int updated = store.jdbc().update("UPDATE " + cat.table + " SET " + b.stockColumn + " = " + b.stockColumn
                    + " - ? WHERE id = ? AND " + b.stockColumn + " >= ?", l.qty, l.productId, l.qty);
            if (updated != 1) throw new PlatformException("Sorry, '" + l.name + "' just sold out.");
            Map<String, Object> row = new LinkedHashMap<>();
            row.put(b.lineOrderFk, orderId);
            row.put(b.lineProductFk, l.productId);
            row.put("qty", l.qty);
            row.put("unit_price", l.unitPrice);
            row.put("line_total", l.lineTotal());
            store.insert(lineE, row);
        }
        m.afterCheckout(c, b, orderId, order, lines);
        usage.event(vk, orderE.key, "ORDER", lines.size() + " lines", username, (BigDecimal) order.get(b.totalColumn));
        return orderId;
    }

    /** Puts the quantities of an order's lines back into stock (cancel / return). */
    public void restock(Ctx c, long orderId) { HookUtil.restock(c, orderId); }
}
