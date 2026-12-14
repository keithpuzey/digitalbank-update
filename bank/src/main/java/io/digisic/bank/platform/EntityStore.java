package io.digisic.bank.platform;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Component;

/**
 * Portable JDBC access for any {@link EntityDef}. Column and table names always come from the
 * definitions (never from request input), so the SQL assembled here cannot be injected.
 */
@Component
public class EntityStore {

    public static class Option {
        public final long id;
        public final String label;
        public Option(long id, String label) { this.id = id; this.label = label; }
        public long getId() { return id; }
        public String getLabel() { return label; }
    }

    public static class Query {
        public String search;
        public final Map<String, String> filters = new LinkedHashMap<>();
        public String owner;
        public int page;
        public int size = 12;
        public String extraWhere;
        public Object[] extraArgs = new Object[0];
    }

    public static class Page {
        public final List<Map<String, Object>> rows;
        public final long total;
        public final int page, size;
        public Page(List<Map<String, Object>> rows, long total, int page, int size) {
            this.rows = rows; this.total = total; this.page = page; this.size = size;
        }
        public int getPages() { return (int) Math.max(1, (total + size - 1) / size); }
        public List<Map<String, Object>> getRows() { return rows; }
        public long getTotal() { return total; }
        public int getPage() { return page; }
        public int getSize() { return size; }
        public boolean isHasPrev() { return page > 0; }
        public boolean isHasNext() { return page + 1 < getPages(); }
    }

    private final JdbcTemplate jdbc;
    private final VerticalRegistry registry;

    public EntityStore(JdbcTemplate jdbc, VerticalRegistry registry) {
        this.jdbc = jdbc;
        this.registry = registry;
    }

    public JdbcTemplate jdbc() { return jdbc; }

    /** Reloads the choices of drop-downs that are backed by a query, so newly added rows (a new medicine, say) show up straight away. */
    public void refreshOptions(EntityDef e) {
        for (EntityDef.Field f : e.fields.values()) {
            if (f.optionsSql == null) continue;
            try {
                List<String> rows = jdbc.queryForList(f.optionsSql, String.class);
                if (!rows.isEmpty()) f.options = rows;
            } catch (RuntimeException ex) { /* keep the previous or fallback options */ }
        }
    }

    // ------------------------------------------------------------------ reads

    public Map<String, Object> find(EntityDef e, long id) {
        try {
            return jdbc.queryForMap("SELECT * FROM " + e.table + " WHERE id = ?", id);
        } catch (EmptyResultDataAccessException ex) {
            return null;
        }
    }

    public Page list(VerticalDef v, EntityDef e, Query q) {
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> args = new ArrayList<>();
        if (q.owner != null && e.hasUsername()) {
            where.append(" AND username = ?");
            args.add(q.owner);
        }
        if (q.search != null && !q.search.isBlank() && !e.searchColumns.isEmpty()) {
            where.append(" AND (");
            boolean first = true;
            for (String c : e.searchColumns) {
                if (!first) where.append(" OR ");
                where.append("LOWER(").append(c).append(") LIKE ?");
                args.add("%" + q.search.trim().toLowerCase() + "%");
                first = false;
            }
            where.append(")");
        }
        for (Map.Entry<String, String> f : q.filters.entrySet()) {
            EntityDef.Field fd = e.field(f.getKey());
            boolean statusCol = "status".equals(f.getKey()) && e.hasStatus();
            if ((fd == null && !statusCol) || f.getValue() == null || f.getValue().isBlank()) continue;
            if (fd != null && fd.isRef()) {
                try { args.add(Long.parseLong(f.getValue())); } catch (NumberFormatException ex) { continue; }
            } else {
                args.add(f.getValue());
            }
            where.append(" AND ").append(f.getKey()).append(" = ?");
        }
        if (q.extraWhere != null) {
            where.append(" AND (").append(q.extraWhere).append(")");
            for (Object o : q.extraArgs) args.add(o);
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM " + e.table + where, Long.class, args.toArray());
        int page = Math.max(0, q.page);
        List<Map<String, Object>> rows = fetchPage("SELECT * FROM " + e.table + where + " ORDER BY " + e.orderBy,
                args.toArray(), page * q.size, q.size);
        decorate(v, e, rows);
        return new Page(rows, total == null ? 0 : total, page, q.size);
    }

    /** Portable "skip N, take M" without vendor specific LIMIT/OFFSET syntax. */
    private List<Map<String, Object>> fetchPage(String sql, Object[] args, int skip, int take) {
        return jdbc.query(con -> {
            PreparedStatement ps = con.prepareStatement(sql);
            ps.setMaxRows(skip + take);
            for (int i = 0; i < args.length; i++) ps.setObject(i + 1, args[i]);
            return ps;
        }, rs -> {
            List<Map<String, Object>> out = new ArrayList<>();
            org.springframework.jdbc.core.ColumnMapRowMapper mapper = new org.springframework.jdbc.core.ColumnMapRowMapper();
            int n = 0;
            while (rs.next()) {
                if (n++ < skip) continue;
                out.add(mapper.mapRow(rs, n));
            }
            return out;
        });
    }

    public List<Map<String, Object>> recent(VerticalDef v, EntityDef e, String owner, int n) {
        Query q = new Query();
        q.owner = owner;
        q.size = n;
        return list(v, e, q).rows;
    }

    public List<Map<String, Object>> children(VerticalDef v, EntityDef parent, EntityDef.Child c, long parentId, int max) {
        EntityDef ce = v.entity(c.entity);
        Query q = new Query();
        q.size = max;
        q.extraWhere = c.fkColumn + " = ?";
        q.extraArgs = new Object[] { parentId };
        return list(v, ce, q).rows;
    }

    /** Adds {@code <column>__label} for every REF field so templates can show names instead of ids. */
    public void decorate(VerticalDef v, EntityDef e, List<Map<String, Object>> rows) {
        for (EntityDef.Field f : e.fields.values()) {
            if (!f.isRef() || rows.isEmpty()) continue;
            EntityDef target = v.entity(f.refEntity);
            if (target == null) continue;
            Set<Long> ids = new HashSet<>();
            for (Map<String, Object> r : rows) {
                Object o = r.get(f.column);
                if (o instanceof Number) ids.add(((Number) o).longValue());
            }
            if (ids.isEmpty()) continue;
            StringBuilder in = new StringBuilder();
            for (int i = 0; i < ids.size(); i++) in.append(i == 0 ? "?" : ",?");
            Map<Long, String> labels = new HashMap<>();
            jdbc.query("SELECT id, " + f.refColumn + " FROM " + target.table + " WHERE id IN (" + in + ")",
                    rs -> { labels.put(rs.getLong(1), rs.getString(2)); }, ids.toArray());
            for (Map<String, Object> r : rows) {
                Object o = r.get(f.column);
                if (o instanceof Number) r.put(f.getLabelColumn(), labels.get(((Number) o).longValue()));
            }
        }
    }

    public void decorate(VerticalDef v, EntityDef e, Map<String, Object> row) {
        if (row == null) return;
        List<Map<String, Object>> one = new ArrayList<>();
        one.add(row);
        decorate(v, e, one);
    }

    /** Choices for a REF field. Records of other users are never offered to a non-admin. */
    public List<Option> options(VerticalDef v, EntityDef.Field f, String username, boolean admin) {
        EntityDef target = v.entity(f.refEntity);
        if (target == null) return List.of();
        StringBuilder sql = new StringBuilder("SELECT id, " + f.refColumn + " FROM " + target.table + " WHERE 1=1");
        List<Object> args = new ArrayList<>();
        if (target.isRecord() && !admin) {
            sql.append(" AND username = ?");
            args.add(username);
        }
        if (f.refWhere != null) sql.append(" AND (").append(f.refWhere).append(")");
        sql.append(" ORDER BY ").append(target.isCatalog() ? f.refColumn : "id DESC");
        List<Option> out = new ArrayList<>();
        jdbc.query(con -> {
            PreparedStatement ps = con.prepareStatement(sql.toString());
            ps.setMaxRows(500);
            for (int i = 0; i < args.size(); i++) ps.setObject(i + 1, args.get(i));
            return ps;
        }, rs -> { out.add(new Option(rs.getLong(1), rs.getString(2))); });
        return out;
    }

    public long count(String sql, Object... args) {
        Long n = jdbc.queryForObject(sql, Long.class, args);
        return n == null ? 0 : n;
    }

    public BigDecimal sum(String sql, Object... args) {
        BigDecimal n = jdbc.queryForObject(sql, BigDecimal.class, args);
        return n == null ? BigDecimal.ZERO : n;
    }

    // ----------------------------------------------------------------- writes

    public long insert(EntityDef e, Map<String, Object> values) {
        Map<String, Object> v = new LinkedHashMap<>(values);
        v.remove("id");
        if (e.hasCreatedAt() && !v.containsKey("created_at")) v.put("created_at", new Timestamp(System.currentTimeMillis()));
        if (e.hasStatus() && !v.containsKey("status")) v.put("status", e.initialStatus());
        List<String> cols = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        for (Map.Entry<String, Object> en : v.entrySet()) {
            if (!isKnownColumn(e, en.getKey())) continue;
            cols.add(en.getKey());
            args.add(en.getValue());
        }
        StringBuilder ph = new StringBuilder();
        for (int i = 0; i < cols.size(); i++) ph.append(i == 0 ? "?" : ",?");
        String sql = "INSERT INTO " + e.table + " (" + String.join(",", cols) + ") VALUES (" + ph + ")";
        KeyHolder kh = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int i = 0; i < args.size(); i++) ps.setObject(i + 1, args.get(i));
            return ps;
        }, kh);
        // id is always the first column of every table, so the first generated key is the id on every database.
        Map<String, Object> keys = kh.getKeyList().isEmpty() ? null : kh.getKeyList().get(0);
        if (keys == null || keys.isEmpty()) throw new IllegalStateException("No generated key for " + e.table);
        Object first = keys.values().iterator().next();
        return ((Number) first).longValue();
    }

    public int update(EntityDef e, long id, Map<String, Object> values) {
        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        for (Map.Entry<String, Object> en : values.entrySet()) {
            if ("id".equals(en.getKey()) || !isKnownColumn(e, en.getKey())) continue;
            sets.add(en.getKey() + " = ?");
            args.add(en.getValue());
        }
        if (sets.isEmpty()) return 0;
        args.add(id);
        return jdbc.update("UPDATE " + e.table + " SET " + String.join(", ", sets) + " WHERE id = ?", args.toArray());
    }

    public int delete(EntityDef e, long id) {
        return jdbc.update("DELETE FROM " + e.table + " WHERE id = ?", id);
    }

    private boolean isKnownColumn(EntityDef e, String col) {
        return e.expectedColumns().contains(col);
    }

    // ---------------------------------------------------------- value parsing

    /** Converts a posted form/JSON value into the Java type of the column. Returns null for blank input. */
    public static Object coerce(EntityDef.Field f, Object raw) {
        if (raw == null) return null;
        String s = raw.toString().trim();
        if (s.isEmpty()) return null;
        try {
            switch (f.type) {
                case INT: return new BigDecimal(s).intValueExact();
                case DECIMAL:
                case MONEY: return new BigDecimal(s);
                case REF: return Long.valueOf(new BigDecimal(s).longValueExact());
                case FLAG: return ("1".equals(s) || "true".equalsIgnoreCase(s) || "on".equalsIgnoreCase(s) || "yes".equalsIgnoreCase(s)) ? 1 : 0;
                case DATE: return java.sql.Date.valueOf(LocalDate.parse(s.length() > 10 ? s.substring(0, 10) : s));
                case DATETIME: return Timestamp.valueOf(LocalDateTime.parse(s.length() == 16 ? s + ":00" : s.replace(' ', 'T')));
                default: return s;
            }
        } catch (NumberFormatException | ArithmeticException | DateTimeParseException ex) {
            throw new PlatformException("'" + f.label + "' has an invalid value.");
        }
    }
}
