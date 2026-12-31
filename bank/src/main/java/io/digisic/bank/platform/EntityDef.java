package io.digisic.bank.platform;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Describes one business object of a vertical (a catalogue item, an order, a claim ...).
 * The generic controllers, API, forms, validation and schema check are all driven from this metadata,
 * so a vertical is "a definition + a migration + a hook" rather than a pile of bespoke screens.
 */
public class EntityDef {

    /** CATALOG: shared reference data (admins edit, everyone reads). RECORD: owned by a user. */
    public enum Kind { CATALOG, RECORD }

    public enum Type { TEXT, TEXTAREA, INT, DECIMAL, MONEY, DATE, DATETIME, SELECT, REF, FLAG }

    // ------------------------------------------------------------------ field

    public static class Field {
        public final String column;
        public final String label;
        public final Type type;
        public boolean required;
        /** Set by the system/hook, never shown on the create form. */
        public boolean system;
        public boolean hideList;
        public List<String> options = List.of();
        /** When set, the option list is read from the database each time it is needed (for example the medicines in stock). */
        public String optionsSql;
        public String refEntity;
        public String refColumn;
        public String refWhere;
        public String help;
        public String def;
        /** Profile value that starts this field on a create form (see ProfileDefaults), for example "fullName" or "address". */
        public String profile;
        public int maxLen;
        public Integer min;
        public Integer max;

        public Field(String column, String label, Type type) {
            this.column = column;
            this.label = label;
            this.type = type;
            this.maxLen = type == Type.TEXTAREA ? 800 : 120;
        }

        public Field req() { this.required = true; return this; }
        public Field sys() { this.system = true; return this; }
        public Field hide() { this.hideList = true; return this; }
        public Field help(String h) { this.help = h; return this; }
        public Field def(String d) { this.def = d; return this; }
        public Field profile(String key) { this.profile = key; return this; }
        public Field len(int n) { this.maxLen = n; return this; }
        public Field range(int lo, int hi) { this.min = lo; this.max = hi; return this; }
        public Field where(String sql) { this.refWhere = sql; return this; }

        public boolean isNumber() { return type == Type.INT || type == Type.DECIMAL || type == Type.MONEY; }
        public boolean isRef() { return type == Type.REF; }
        public boolean isSelect() { return type == Type.SELECT; }
        public String getLabelColumn() { return column + "__label"; }
    }

    // ----------------------------------------------------------- action / link

    /** A status transition a user (or admin) can trigger on a record. */
    public static class Action {
        public final String key;
        public final String label;
        public final String icon;
        public final String style;
        public List<String> from = List.of();
        public String to;
        public boolean adminOnly;
        public final java.util.Set<String> roles = new java.util.LinkedHashSet<>();
        public String confirm;
        public final Map<String, Object> sets = new LinkedHashMap<>();

        Action(String key, String label, String icon, String style) {
            this.key = key; this.label = label; this.icon = icon; this.style = style;
        }
        public Action from(String... s) { this.from = Arrays.asList(s); return this; }
        public Action to(String s) { this.to = s; return this; }
        public Action admin() { this.adminOnly = true; return this; }
        /** Only these roles (scenarios) may run it, besides platform operators. Implies staff-only. */
        public Action forRoles(String... r) { this.adminOnly = true; this.roles.addAll(Arrays.asList(r)); return this; }
        public boolean allowed(boolean admin, String role, boolean owner) {
            if (admin) return true;
            if (!roles.isEmpty()) return role != null && roles.contains(role);
            return !adminOnly && owner;
        }
        public Action confirm(String c) { this.confirm = c; return this; }
        public Action set(String column, Object value) { this.sets.put(column, value); return this; }
    }

    /** "Do something with this record": opens the create form of another entity pre-filled with a reference. */
    public static class Cta {
        public final String label, icon, targetEntity, refColumn;
        public final java.util.Set<String> roles = new java.util.LinkedHashSet<>();
        Cta(String label, String icon, String targetEntity, String refColumn) {
            this.label = label; this.icon = icon; this.targetEntity = targetEntity; this.refColumn = refColumn;
        }
    }

    /** Related rows listed on the detail page (for example the reviews of a product). */
    public static class Child {
        public final String entity, fkColumn, label;
        Child(String entity, String fkColumn, String label) {
            this.entity = entity; this.fkColumn = fkColumn; this.label = label;
        }
    }

    // ------------------------------------------------------------------ state

    public final String key;
    public final String table;
    public final String label;
    public final String plural;
    public final String icon;
    public final Kind kind;
    public final Map<String, Field> fields = new LinkedHashMap<>();
    public final List<String> statuses = new ArrayList<>();
    public final List<Action> actions = new ArrayList<>();
    public final List<Cta> ctas = new ArrayList<>();
    public final List<Child> children = new ArrayList<>();
    public String intro;
    public String titleField = "name";
    public String subtitleField;
    public String badgeField;
    public String priceField;
    public List<String> listColumns = new ArrayList<>();
    public List<String> searchColumns = new ArrayList<>();
    public List<String> facetColumns = new ArrayList<>();
    public boolean grid;
    /** How the list is drawn: null = table (or cards when grid), "board" = columns by status, "tickets" = boarding-pass style cards, "cards" = rich record cards, "agenda" = dated timeline. */
    public String view;
    public boolean userCreatable;
    public boolean adminEditable;
    public String revenueField;
    public String orderBy;
    public String createLabel;
    /** Not listed in the vertical menu (reachable only as related rows, e.g. tracking events). */
    public boolean hidden;
    /** Scenario roles: who sees all rows, who may edit the catalogue, who may create, and which roles see the menu entry (empty = all). */
    public final java.util.Set<String> viewAllRoles = new java.util.LinkedHashSet<>();
    public final java.util.Set<String> editRoles = new java.util.LinkedHashSet<>();
    public final java.util.Set<String> createRoles = new java.util.LinkedHashSet<>();
    public final java.util.Set<String> visibleRoles = new java.util.LinkedHashSet<>();
    private Field last;
    private final Map<String, Field> builtins = new LinkedHashMap<>();

    private EntityDef(String key, String table, String label, String plural, String icon, Kind kind) {
        this.key = key; this.table = table; this.label = label; this.plural = plural; this.icon = icon; this.kind = kind;
        this.userCreatable = kind == Kind.RECORD;
        this.adminEditable = kind == Kind.CATALOG;
        this.orderBy = kind == Kind.RECORD ? "id DESC" : "id";
        this.createLabel = "New " + label.toLowerCase();
        builtins.put("id", new Field("id", "#", Type.INT));
        builtins.put("username", new Field("username", "Customer", Type.TEXT));
        builtins.put("created_at", new Field("created_at", "Created", Type.DATETIME));
        builtins.put("status", new Field("status", "Status", Type.TEXT));
    }

    public static EntityDef catalog(String key, String table, String label, String plural, String icon) {
        return new EntityDef(key, table, label, plural, icon, Kind.CATALOG);
    }

    public static EntityDef record(String key, String table, String label, String plural, String icon) {
        return new EntityDef(key, table, label, plural, icon, Kind.RECORD);
    }

    // --------------------------------------------------------------- builders

    private EntityDef add(Field f) { fields.put(f.column, f); last = f; return this; }

    public EntityDef text(String c, String l) { return add(new Field(c, l, Type.TEXT)); }
    public EntityDef area(String c, String l) { return add(new Field(c, l, Type.TEXTAREA)); }
    public EntityDef intf(String c, String l) { return add(new Field(c, l, Type.INT)); }
    public EntityDef dec(String c, String l) { return add(new Field(c, l, Type.DECIMAL)); }
    public EntityDef money(String c, String l) { return add(new Field(c, l, Type.MONEY)); }
    public EntityDef date(String c, String l) { return add(new Field(c, l, Type.DATE)); }
    public EntityDef datetime(String c, String l) { return add(new Field(c, l, Type.DATETIME)); }
    public EntityDef flag(String c, String l) { return add(new Field(c, l, Type.FLAG)); }

    public EntityDef select(String c, String l, String... options) {
        add(new Field(c, l, Type.SELECT));
        last.options = Arrays.asList(options);
        return this;
    }

    /** A drop-down whose choices come from a query returning one text column; {@code fallback} is used when the query returns nothing. */
    public EntityDef selectFrom(String c, String l, String sql, String... fallback) {
        add(new Field(c, l, Type.SELECT));
        last.options = Arrays.asList(fallback);
        last.optionsSql = sql;
        return this;
    }

    /** Reference to a row of another entity of the same vertical, shown using {@code displayColumn}. */
    public EntityDef ref(String c, String l, String entityKey, String displayColumn) {
        add(new Field(c, l, Type.REF));
        last.refEntity = entityKey;
        last.refColumn = displayColumn;
        return this;
    }

    // modifiers apply to the most recently added field
    public EntityDef req() { last.req(); return this; }
    public EntityDef sys() { last.sys(); return this; }
    public EntityDef hide() { last.hide(); return this; }
    public EntityDef help(String h) { last.help(h); return this; }
    public EntityDef def(String d) { last.def(d); return this; }
    /** Starts this field with a value from the signed-in user's profile on create forms (see ProfileDefaults). */
    public EntityDef profile(String key) { last.profile(key); return this; }
    public EntityDef len(int n) { last.len(n); return this; }
    public EntityDef range(int lo, int hi) { last.range(lo, hi); return this; }
    public EntityDef where(String sql) { last.where(sql); return this; }

    public EntityDef intro(String s) { this.intro = s; return this; }
    public EntityDef title(String c) { this.titleField = c; return this; }
    public EntityDef subtitle(String c) { this.subtitleField = c; return this; }
    public EntityDef badge(String c) { this.badgeField = c; return this; }
    public EntityDef price(String c) { this.priceField = c; return this; }
    public EntityDef list(String... c) { this.listColumns = new ArrayList<>(Arrays.asList(c)); return this; }
    public EntityDef search(String... c) { this.searchColumns = new ArrayList<>(Arrays.asList(c)); return this; }
    public EntityDef facets(String... c) { this.facetColumns = new ArrayList<>(Arrays.asList(c)); return this; }
    public EntityDef grid() { this.grid = true; return this; }
    public EntityDef view(String v) { this.view = v; return this; }
    public String getView() { return view; }
    /** The date or time field an agenda is ordered by. */
    public Field getAgendaField() {
        for (Field f : fields.values()) if (f.type == Type.DATETIME) return f;
        for (Field f : fields.values()) if (f.type == Type.DATE) return f;
        return null;
    }
    public EntityDef revenue(String c) { this.revenueField = c; return this; }
    public EntityDef order(String sql) { this.orderBy = sql; return this; }
    public EntityDef createLabel(String s) { this.createLabel = s; return this; }
    public EntityDef hidden() { this.hidden = true; return this; }
    public EntityDef viewAll(String... r) { viewAllRoles.addAll(Arrays.asList(r)); return this; }
    public EntityDef editableBy(String... r) { this.adminEditable = true; editRoles.addAll(Arrays.asList(r)); return this; }
    public EntityDef createdBy(String... r) { this.userCreatable = true; createRoles.addAll(Arrays.asList(r)); return this; }
    public EntityDef onlyFor(String... r) { visibleRoles.addAll(Arrays.asList(r)); return this; }
    public EntityDef staffAction(String role, String key, String label, String icon, String style, String to, String... from) {
        adminAction(key, label, icon, style, to, from); lastAction().forRoles(role); return this;
    }
    public EntityDef ctaFor(String... r) { ctas.get(ctas.size() - 1).roles.addAll(Arrays.asList(r)); return this; }
    public boolean seesAll(boolean admin, String role) { return admin || (role != null && viewAllRoles.contains(role)); }
    public boolean canEdit(boolean admin, String role) { return adminEditable && (admin || (role != null && editRoles.contains(role))); }
    public boolean canCreate(boolean admin, String role) {
        if (canEdit(admin, role)) return true;
        return userCreatable && (createRoles.isEmpty() || admin || (role != null && createRoles.contains(role)));
    }
    /** Owner-only actions belong to the end customer's role: a doctor or pharmacist who happens to own a row does not get them. */
    public boolean ownsAs(String role, boolean owner) { return owner && (role == null || !viewAllRoles.contains(role)); }
    public boolean visibleTo(String role) { return visibleRoles.isEmpty() || role == null || visibleRoles.contains(role); }
    public List<Cta> ctasFor(String role) {
        List<Cta> out = new ArrayList<>();
        for (Cta c : ctas) if (c.roles.isEmpty() || role == null || c.roles.contains(role)) out.add(c);
        return out;
    }
    public boolean isGrid() { return grid; }
    public boolean isHidden() { return hidden; }
    public EntityDef systemOnly() { this.userCreatable = false; this.adminEditable = false; return this; }
    public EntityDef adminOnlyCreate() { this.userCreatable = false; this.adminEditable = true; return this; }

    public EntityDef statuses(String... s) { this.statuses.addAll(Arrays.asList(s)); return this; }

    public EntityDef action(String key, String label, String icon, String style, String to, String... from) {
        actions.add(new Action(key, label, icon, style).to(to).from(from));
        return this;
    }

    public EntityDef adminAction(String key, String label, String icon, String style, String to, String... from) {
        actions.add(new Action(key, label, icon, style).to(to).from(from).admin());
        return this;
    }

    /** Fine-tune the most recently added action. */
    public Action lastAction() { return actions.get(actions.size() - 1); }

    public EntityDef cta(String label, String icon, String targetEntity, String refColumn) {
        ctas.add(new Cta(label, icon, targetEntity, refColumn));
        return this;
    }

    public EntityDef child(String entity, String fkColumn, String label) {
        children.add(new Child(entity, fkColumn, label));
        return this;
    }

    // ---------------------------------------------------------------- queries

    public boolean isRecord() { return kind == Kind.RECORD; }
    public boolean isCatalog() { return kind == Kind.CATALOG; }
    public boolean hasStatus() { return !statuses.isEmpty(); }
    public String initialStatus() { return statuses.isEmpty() ? null : statuses.get(0); }
    public Field field(String column) { return fields.get(column); }
    public Field builtin(String column) { return builtins.get(column); }

    public Action action(String key) {
        for (Action a : actions) if (a.key.equals(key)) return a;
        return null;
    }

    /** Columns shown in list tables: explicit list, else the first few visible fields. */
    /** Relabels the built-in owner column, e.g. "Patient" instead of "Customer". */
    public EntityDef userLabel(String label) { builtins.put("username", new Field("username", label, Type.TEXT)); return this; }

    /** The list columns, without the owner column when the viewer only sees their own rows. */
    public List<Field> listFieldsFor(boolean seesAll) {
        List<Field> out = new ArrayList<>();
        for (Field f : listFields()) if (seesAll || !"username".equals(f.column)) out.add(f);
        return out;
    }

    public List<Field> listFields() {
        List<Field> out = new ArrayList<>();
        if (!listColumns.isEmpty()) {
            for (String c : listColumns) { Field f = fields.get(c); if (f == null) f = builtins.get(c); if (f != null) out.add(f); }
            return out;
        }
        for (Field f : fields.values()) { if (!f.hideList && out.size() < 6) out.add(f); }
        return out;
    }

    public List<Field> formFields() {
        List<Field> out = new ArrayList<>();
        for (Field f : fields.values()) if (!f.system) out.add(f);
        return out;
    }

    public List<Field> facetFields() {
        List<Field> out = new ArrayList<>();
        for (String c : facetColumns) { Field f = fields.get(c); if (f != null) out.add(f); }
        return out;
    }

    /** Every database column this entity expects to exist (used by the start-up schema check). */
    public List<String> expectedColumns() {
        List<String> cols = new ArrayList<>();
        cols.add("id");
        if (isRecord() && fields.get("username") == null) cols.add("username");
        if (hasCreatedAt() && fields.get("created_at") == null) cols.add("created_at");
        if (hasStatus() && fields.get("status") == null) cols.add("status");
        cols.addAll(fields.keySet());
        return cols;
    }

    public boolean hasCreatedAt() { return isRecord() || fields.containsKey("created_at"); }
    public boolean hasUsername() { return isRecord(); }
}
