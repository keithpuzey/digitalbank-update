package io.digisic.bank.platform;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Validation, domain hooks, persistence and usage events for every vertical entity (shared by web and REST). */
@Service
public class EntityService {

    private final VerticalRegistry registry;
    private final EntityStore store;
    private final UsageService usage;

    public EntityService(VerticalRegistry registry, EntityStore store, UsageService usage) {
        this.registry = registry;
        this.store = store;
        this.usage = usage;
    }

    public Ctx ctx(String vk, String username, boolean admin) {
        return new Ctx(username, admin, store, registry.get(vk));
    }

    private VerticalModule module(String vk) {
        VerticalModule m = registry.module(vk);
        if (m == null) throw new PlatformException("Unknown vertical '" + vk + "'.", 404);
        return m;
    }

    private EntityDef entity(VerticalModule m, String ek) {
        EntityDef e = m.definition().entity(ek);
        if (e == null) throw new PlatformException("Unknown item type '" + ek + "'.", 404);
        return e;
    }

    // ------------------------------------------------------------------ create

    @Transactional
    public long create(String vk, String ek, Map<String, ?> params, String username, boolean admin) {
        return create(vk, ek, params, username, admin, null);
    }

    @Transactional
    public long create(String vk, String ek, Map<String, ?> params, String username, boolean admin, String role) {
        VerticalModule m = module(vk);
        EntityDef e = entity(m, ek);
        if (!e.canCreate(admin, role))
            throw new PlatformException("You cannot create " + e.plural.toLowerCase() + " here.", 403);
        Ctx c = new Ctx(username, admin, store, m.definition(), role);
        Map<String, Object> values = parse(c, e, params, true);
        if (e.isRecord()) values.put("username", username);
        m.beforeCreate(c, e, values);
        long id;
        try {
            id = store.insert(e, values);
        } catch (DataIntegrityViolationException ex) {
            throw new PlatformException("Could not save: a value is missing or too long.");
        }
        m.afterCreate(c, e, id, values);
        usage.event(vk, e.key, "CREATED", e.label + " #" + id, username, amountOf(e, values));
        return id;
    }

    // ------------------------------------------------------------------ update

    @Transactional
    public void update(String vk, String ek, long id, Map<String, ?> params, String username, boolean admin) {
        update(vk, ek, id, params, username, admin, null);
    }

    @Transactional
    public void update(String vk, String ek, long id, Map<String, ?> params, String username, boolean admin, String role) {
        VerticalModule m = module(vk);
        EntityDef e = entity(m, ek);
        if (!e.canEdit(admin, role)) throw new PlatformException("You are not allowed to change " + e.plural.toLowerCase() + ".", 403);
        if (store.find(e, id) == null) throw new PlatformException(e.label + " not found.", 404);
        Ctx c = new Ctx(username, admin, store, m.definition(), role);
        Map<String, Object> values = parse(c, e, params, false);
        m.beforeUpdate(c, e, id, values);
        try {
            store.update(e, id, values);
        } catch (DataIntegrityViolationException ex) {
            throw new PlatformException("Could not save: a value is missing or too long.");
        }
        usage.event(vk, e.key, "UPDATED", e.label + " #" + id, username, null);
    }

    @Transactional
    public void delete(String vk, String ek, long id, String username, boolean admin) {
        delete(vk, ek, id, username, admin, null);
    }

    @Transactional
    public void delete(String vk, String ek, long id, String username, boolean admin, String role) {
        VerticalModule m = module(vk);
        EntityDef e = entity(m, ek);
        if (!e.canEdit(admin, role)) throw new PlatformException("You are not allowed to delete " + e.plural.toLowerCase() + ".", 403);
        try {
            store.delete(e, id);
        } catch (DataIntegrityViolationException ex) {
            throw new PlatformException("This " + e.label.toLowerCase() + " is referenced by other records and cannot be deleted.");
        }
        usage.event(vk, e.key, "DELETED", e.label + " #" + id, username, null);
    }

    // ------------------------------------------------------------------ action

    @Transactional
    public void action(String vk, String ek, long id, String actionKey, String username, boolean admin) {
        action(vk, ek, id, actionKey, username, admin, null);
    }

    @Transactional
    public void action(String vk, String ek, long id, String actionKey, String username, boolean admin, String role) {
        VerticalModule m = module(vk);
        EntityDef e = entity(m, ek);
        Map<String, Object> rec = store.find(e, id);
        if (rec == null) throw new PlatformException(e.label + " not found.", 404);
        EntityDef.Action a = e.action(actionKey);
        if (a == null) throw new PlatformException("Unknown action.", 404);
        boolean owner = username != null && username.equals(rec.get("username"));
        if (!a.allowed(admin, role, e.ownsAs(role, owner))) throw new PlatformException("You are not allowed to do that.", 403);
        String current = (String) rec.get("status");
        if (!a.from.isEmpty() && !a.from.contains(current))
            throw new PlatformException("'" + a.label + "' is not available while the status is " + current + ".");
        Ctx c = new Ctx(username, admin, store, m.definition(), role);
        Map<String, Object> sets = new LinkedHashMap<>(a.sets);
        m.beforeAction(c, e, rec, a, sets);
        if (a.to != null) sets.put("status", a.to);
        store.update(e, id, sets);
        Map<String, Object> after = store.find(e, id);
        m.afterAction(c, e, after, a);
        usage.event(vk, e.key, "ACTION", a.key + " on " + e.label + " #" + id, username, null);
    }

    // ------------------------------------------------------------- validation

    /** Converts raw form/JSON input into typed column values, enforcing required fields, ranges, options and references. */
    private Map<String, Object> parse(Ctx c, EntityDef e, Map<String, ?> params, boolean creating) {
        Map<String, Object> values = new LinkedHashMap<>();
        store.refreshOptions(e);
        for (EntityDef.Field f : e.formFields()) {
            boolean present = params.containsKey(f.column);
            if (!creating && !present && f.type != EntityDef.Type.FLAG) continue;
            Object raw = present ? params.get(f.column) : null;
            if (raw instanceof List<?> l) raw = l.isEmpty() ? null : l.get(0);
            if (f.type == EntityDef.Type.FLAG && raw == null) raw = "0";
            Object val = EntityStore.coerce(f, raw);
            if (val == null && f.def != null && creating) val = EntityStore.coerce(f, f.def);
            if (val == null) {
                if (f.required) throw new PlatformException(f.label + " is required.");
                values.put(f.column, null);
                continue;
            }
            if (val instanceof String s) {
                if (s.length() > f.maxLen) throw new PlatformException(f.label + " is too long (maximum " + f.maxLen + " characters).");
                if (f.type == EntityDef.Type.SELECT && !f.options.contains(s))
                    throw new PlatformException(f.label + " must be one of: " + String.join(", ", f.options) + ".");
            }
            if (val instanceof Number n && f.min != null && n.doubleValue() < f.min)
                throw new PlatformException(f.label + " must be at least " + f.min + ".");
            if (val instanceof Number n && f.max != null && n.doubleValue() > f.max)
                throw new PlatformException(f.label + " must be at most " + f.max + ".");
            if (val instanceof BigDecimal bd && bd.signum() < 0 && f.type == EntityDef.Type.MONEY)
                throw new PlatformException(f.label + " cannot be negative.");
            if (f.isRef()) checkReference(c, f, (Long) val);
            values.put(f.column, val);
        }
        return values;
    }

    private void checkReference(Ctx c, EntityDef.Field f, long id) {
        EntityDef target = c.vertical.entity(f.refEntity);
        if (target == null) throw new PlatformException("Invalid reference for " + f.label + ".");
        StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM " + target.table + " WHERE id = ?");
        boolean scoped = target.isRecord() && !target.seesAll(c.admin, c.role);
        Object[] args = scoped ? new Object[] { id, c.username } : new Object[] { id };
        if (scoped) sql.append(" AND username = ?");
        if (f.refWhere != null) sql.append(" AND (").append(f.refWhere).append(")");
        if (store.count(sql.toString(), args) == 0) throw new PlatformException("'" + f.label + "' is not available.");
    }

    private BigDecimal amountOf(EntityDef e, Map<String, Object> values) {
        if (e.revenueField == null) return null;
        Object o = values.get(e.revenueField);
        return o instanceof BigDecimal b ? b : null;
    }

    public List<Map<String, Object>> noop() { return List.of(); }
}
