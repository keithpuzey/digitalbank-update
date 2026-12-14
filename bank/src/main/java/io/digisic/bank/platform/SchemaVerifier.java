package io.digisic.bank.platform;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import javax.sql.DataSource;

import org.springframework.stereotype.Component;

/** Confirms that every table and column the verticals expect exists, so code and database can never silently drift. */
@Component
public class SchemaVerifier {

    public static class Check {
        public final String vertical, entity, table;
        public final List<String> missing = new ArrayList<>();
        public boolean tableMissing;
        public Check(String vertical, String entity, String table) { this.vertical = vertical; this.entity = entity; this.table = table; }
        public boolean isOk() { return !tableMissing && missing.isEmpty(); }
        public String getVertical() { return vertical; }
        public String getEntity() { return entity; }
        public String getTable() { return table; }
        public List<String> getMissing() { return missing; }
        public boolean isTableMissing() { return tableMissing; }
    }

    private final DataSource ds;
    private final VerticalRegistry registry;
    private volatile List<Check> last = List.of();

    public SchemaVerifier(DataSource ds, VerticalRegistry registry) {
        this.ds = ds;
        this.registry = registry;
    }

    public List<Check> verify() {
        List<Check> out = new ArrayList<>();
        try (Connection c = ds.getConnection()) {
            DatabaseMetaData md = c.getMetaData();
            for (VerticalDef v : registry.all()) {
                for (EntityDef e : v.entities.values()) {
                    Check chk = new Check(v.key, e.key, e.table);
                    Set<String> cols = columns(md, c, e.table);
                    if (cols.isEmpty()) {
                        chk.tableMissing = true;
                    } else {
                        for (String col : e.expectedColumns()) if (!cols.contains(col.toLowerCase())) chk.missing.add(col);
                    }
                    out.add(chk);
                }
            }
        } catch (Exception ex) {
            throw new IllegalStateException("Schema verification failed: " + ex.getMessage(), ex);
        }
        last = out;
        return out;
    }

    public List<Check> last() { return last; }

    private Set<String> columns(DatabaseMetaData md, Connection c, String table) throws Exception {
        for (String name : new String[] { table.toUpperCase(), table.toLowerCase(), table }) {
            Set<String> cols = new HashSet<>();
            try (ResultSet rs = md.getColumns(c.getCatalog(), null, name, "%")) {
                while (rs.next()) cols.add(rs.getString("COLUMN_NAME").toLowerCase());
            }
            if (!cols.isEmpty()) return cols;
        }
        return Set.of();
    }
}
