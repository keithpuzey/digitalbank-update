package io.digisic.bank.platform;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Helper used by verticals to load demo data without caring about SQL. */
public class Seeder {
    public final VerticalDef vertical;
    public final EntityStore store;
    public final Random rnd = new Random();

    public Seeder(VerticalDef vertical, EntityStore store) {
        this.vertical = vertical;
        this.store = store;
    }

    /** Insert a row: {@code add("product", "sku", "A1", "name", "Lamp")}. Returns the new id. */
    public long add(String entity, Object... kv) {
        EntityDef e = vertical.entity(entity);
        if (e == null) throw new IllegalArgumentException("Unknown entity " + entity);
        Map<String, Object> v = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) v.put((String) kv[i], kv[i + 1]);
        return store.insert(e, v);
    }

    public <T> T pick(List<T> list) { return list.get(rnd.nextInt(list.size())); }
    public int between(int lo, int hi) { return lo + rnd.nextInt(hi - lo + 1); }
    public Date day(int daysFromToday) { return Date.valueOf(LocalDate.now().plusDays(daysFromToday)); }
    public Timestamp at(int daysFromToday, int hour, int minute) {
        return Timestamp.valueOf(LocalDateTime.now().plusDays(daysFromToday).withHour(hour).withMinute(minute).withSecond(0).withNano(0));
    }
    public Timestamp minutesAgo(int minutes) { return Timestamp.valueOf(LocalDateTime.now().minusMinutes(minutes)); }
    public BigDecimal money(double d) { return BigDecimal.valueOf(d).setScale(2, RoundingMode.HALF_UP); }
    public BigDecimal money(BigDecimal d) { return d.setScale(2, RoundingMode.HALF_UP); }
    public String code(String prefix, int digits) {
        StringBuilder sb = new StringBuilder(prefix);
        for (int i = 0; i < digits; i++) sb.append(rnd.nextInt(10));
        return sb.toString();
    }
}
