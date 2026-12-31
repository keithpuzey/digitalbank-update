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
        /** Null = shown to every role. */
        public String role;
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

    /** A scenario inside one demo (for example Doctor, Patient, Pharmacist): its own menu, data scope, actions and home page. */
    public static class Role {
        public final String key, label, icon, tagline;
        public String intro = "";
        public final List<String> highlights = new ArrayList<>();
        public Role(String key, String label, String icon, String tagline) { this.key = key; this.label = label; this.icon = icon; this.tagline = tagline; }
        public Role intro(String s) { this.intro = s; return this; }
        public Role highlight(String... h) { for (String x : h) highlights.add(x); return this; }
        public String getKey() { return key; }
        public String getLabel() { return label; }
        public String getIcon() { return icon; }
        public String getTagline() { return tagline; }
        public String getIntro() { return intro; }
        public List<String> getHighlights() { return highlights; }
    }

    public static class Lookup {
        public final String entity, column, label;
        Lookup(String entity, String column, String label) { this.entity = entity; this.column = column; this.label = label; }
        /** Further entities searched with the same reference box (entity -> column). */
        public final java.util.Map<String, String> also = new java.util.LinkedHashMap<>();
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
    public final Map<String, Role> roles = new LinkedHashMap<>();
    public String defaultRole;

    public VerticalDef(String key, String name, String industry, String icon, String color, String color2) {
        this.key = key; this.name = name; this.industry = industry; this.icon = icon; this.color = color; this.color2 = color2;
    }

    /** Navigation style: "side" (menu on the left, default) or "top" (a bar across the top). */
    public String nav = "side";
    /** Name of the look (css class vt-skin-NAME): colours, type and shape that suit the business. */
    public String skin = "";
    /** Which home screen to draw: storefront, travel, health, crm, dashboard (default), tracker or media. */
    public String homeKind = "dashboard";
    public VerticalDef look(String nav, String skin, String homeKind) { this.nav = nav; this.skin = skin; this.homeKind = homeKind; return this; }
    public boolean isTopNav() { return "top".equals(nav); }
    public String getSkin() { return skin; }
    public String getHomeKind() { return homeKind; }
    public VerticalDef tagline(String s) { this.tagline = s; return this; }
    public VerticalDef intro(String s) { this.intro = s; return this; }
    public VerticalDef highlight(String... s) { for (String h : s) highlights.add(h); return this; }
    public VerticalDef entity(EntityDef e) { entities.put(e.key, e); return this; }
    public VerticalDef kpi(String label, String icon, String sql) { kpis.add(new Kpi(label, icon, sql, false, Format.NUMBER)); return this; }
    public VerticalDef kpiMoney(String label, String icon, String sql) { kpis.add(new Kpi(label, icon, sql, false, Format.MONEY)); return this; }
    /** SQL contains one '?' placeholder that receives the signed-in username. */
    public VerticalDef myKpi(String label, String icon, String sql) { kpis.add(new Kpi(label, icon, sql, true, Format.NUMBER)); return this; }
    public VerticalDef myKpiMoney(String label, String icon, String sql) { kpis.add(new Kpi(label, icon, sql, true, Format.MONEY)); return this; }
    public VerticalDef role(Role r) { roles.put(r.key, r); if (defaultRole == null) defaultRole = r.key; return this; }
    public VerticalDef defaultRole(String k) { this.defaultRole = k; return this; }
    /** Marks the KPI added last as belonging to one role only. */
    public VerticalDef forRole(String role) { kpis.get(kpis.size() - 1).role = role; return this; }
    public boolean hasRoles() { return !roles.isEmpty(); }
    public List<Role> getRoleList() { return new ArrayList<>(roles.values()); }
    public Role role(String key) { return key == null ? null : roles.get(key); }
    public VerticalDef lookup(String entity, String column, String label) { this.lookup = new Lookup(entity, column, label); return this; }
    public VerticalDef lookupAlso(String entity, String column) { this.lookup.also.put(entity, column); return this; }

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

    public List<EntityDef> menuEntities(String role) {
        List<EntityDef> out = new ArrayList<>();
        for (EntityDef e : menuEntities()) if (e.visibleTo(role)) out.add(e);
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

    /**
     * Entity tables, children first, so rows can be deleted without breaking foreign keys. Starts from the reverse of the
     * order the entities were declared in, then moves any table that another table points to (a REF field) after every
     * table that points to it, so the order is right whatever order the entities were declared in.
     */
    public List<EntityDef> deleteOrder() {
        List<EntityDef> out = new ArrayList<>(entities.values());
        java.util.Collections.reverse(out);
        boolean moved = true;
        int guard = out.size() * out.size() + 5;
        while (moved && guard-- > 0) {
            moved = false;
            for (int i = 0; i < out.size() && !moved; i++) {
                EntityDef parent = out.get(i);
                for (int j = i + 1; j < out.size() && !moved; j++) {
                    EntityDef child = out.get(j);
                    if (child == parent) continue;
                    for (EntityDef.Field f : child.fields.values()) {
                        if (f.isRef() && parent.key.equals(f.refEntity)) {   // child points to parent but would be deleted later
                            out.remove(j);
                            out.add(i, child);
                            moved = true;
                            break;
                        }
                    }
                }
            }
        }
        return out;
    }
}
