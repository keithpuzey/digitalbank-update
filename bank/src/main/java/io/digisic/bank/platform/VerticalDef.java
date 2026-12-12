package io.digisic.bank.platform;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** One demo industry: branding, its business objects, dashboard KPIs and (optionally) a shopping basket. */
public class VerticalDef {

    public enum Format { NUMBER, MONEY }

    public static class Kpi {
        public final String label, icon, sql;
        public final boolean perUser;
        public final Format format;
        Kpi(String label, String icon, String sql, boolean perUser, Format format) {
            this.label = label; this.icon = icon; this.sql = sql; this.perUser = perUser; this.format = format;
        }
    }

    /** Shopping basket wiring for retail-style verticals (catalogue entity -> order + order lines). */
    public static class Basket {
        public String catalogEntity, orderEntity, lineEntity;
        public String lineOrderFk = "order_id", lineProductFk = "product_id";
        public String priceColumn = "price", stockColumn = "stock", nameColumn = "name";
        public String subtotalColumn = "subtotal", totalColumn = "total";
        public String itemNoun = "item";
        /** Order columns collected on the checkout form (address, payment method, delivery slot ...). */
        public final List<String> extraColumns = new ArrayList<>();
        public Basket extras(String... cols) { for (String c : cols) extraColumns.add(c); return this; }
        public Basket noun(String n) { this.itemNoun = n; return this; }
    }

    public static class Lookup {
        public final String entity, column, label;
        Lookup(String entity, String column, String label) { this.entity = entity; this.column = column; this.label = label; }
    }

    public final String key;
    /** Brand shown to users, e.g. "DigiShop". */
    public final String name;
    public final String industry;
    public final String icon;
    public final String color;
    public final String color2;
    public String tagline = "";
    public String intro = "";
    public boolean builtIn;
    public String homeUrl;
    public final Map<String, EntityDef> entities = new LinkedHashMap<>();
    public final List<Kpi> kpis = new ArrayList<>();
    public Basket basket;
    public Lookup lookup;
    public List<String> highlights = new ArrayList<>();

    public VerticalDef(String key, String name, String industry, String icon, String color, String color2) {
        this.key = key; this.name = name; this.industry = industry; this.icon = icon; this.color = color; this.color2 = color2;
    }

    public VerticalDef tagline(String s) { this.tagline = s; return this; }
    public VerticalDef intro(String s) { this.intro = s; return this; }
    public VerticalDef highlight(String... s) { for (String h : s) highlights.add(h); return this; }
    public VerticalDef entity(EntityDef e) { entities.put(e.key, e); return this; }
    public VerticalDef kpi(String label, String icon, String sql) { kpis.add(new Kpi(label, icon, sql, false, Format.NUMBER)); return this; }
    public VerticalDef kpiMoney(String label, String icon, String sql) { kpis.add(new Kpi(label, icon, sql, false, Format.MONEY)); return this; }
    /** SQL contains one '?' placeholder that receives the signed-in username. */
    public VerticalDef myKpi(String label, String icon, String sql) { kpis.add(new Kpi(label, icon, sql, true, Format.NUMBER)); return this; }
    public VerticalDef myKpiMoney(String label, String icon, String sql) { kpis.add(new Kpi(label, icon, sql, true, Format.MONEY)); return this; }
    public VerticalDef lookup(String entity, String column, String label) { this.lookup = new Lookup(entity, column, label); return this; }

    public Basket basket(String catalog, String order, String line) {
        basket = new Basket();
        basket.catalogEntity = catalog; basket.orderEntity = order; basket.lineEntity = line;
        return basket;
    }

    public EntityDef entity(String key) { return entities.get(key); }
    public boolean hasBasket() { return basket != null; }

    public List<EntityDef> menuEntities() {
        List<EntityDef> out = new ArrayList<>();
        for (EntityDef e : entities.values()) if (!e.hidden) out.add(e);
        return out;
    }

    public List<EntityDef> catalogs() {
        List<EntityDef> out = new ArrayList<>();
        for (EntityDef e : menuEntities()) if (e.isCatalog()) out.add(e);
        return out;
    }

    public List<EntityDef> records() {
        List<EntityDef> out = new ArrayList<>();
        for (EntityDef e : menuEntities()) if (e.isRecord()) out.add(e);
        return out;
    }

    /** Entity tables, children first, so rows can be deleted without breaking foreign keys. */
    public List<EntityDef> deleteOrder() {
        List<EntityDef> out = new ArrayList<>(entities.values());
        java.util.Collections.reverse(out);
        return out;
    }
}
