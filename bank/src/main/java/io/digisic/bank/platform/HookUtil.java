package io.digisic.bank.platform;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/** Small helpers shared by the vertical hooks. */
public final class HookUtil {
    private HookUtil() {}

    /** Reference number such as DT-4821957. */
    public static String ref(String prefix, int digits) {
        StringBuilder sb = new StringBuilder(prefix);
        for (int i = 0; i < digits; i++) sb.append(ThreadLocalRandom.current().nextInt(10));
        return sb.toString();
    }

    public static BigDecimal bd(Object o) {
        if (o == null) return BigDecimal.ZERO;
        return o instanceof BigDecimal b ? b : new BigDecimal(o.toString());
    }

    public static int i(Object o) { return o == null ? 0 : ((Number) o).intValue(); }
    public static long l(Object o) { return o == null ? 0 : ((Number) o).longValue(); }
    public static BigDecimal round(BigDecimal b) { return b.setScale(2, RoundingMode.HALF_UP); }

    /** Puts the quantities of a basket order's lines back into stock. */
    public static void restock(Ctx c, long orderId) {
        VerticalDef.Basket b = c.vertical.basket;
        EntityDef cat = c.vertical.entity(b.catalogEntity), lineE = c.vertical.entity(b.lineEntity);
        List<Object[]> lines = new ArrayList<>();
        c.jdbc.query("SELECT " + b.lineProductFk + ", qty FROM " + lineE.table + " WHERE " + b.lineOrderFk + " = ?",
                rs -> { lines.add(new Object[] { rs.getLong(1), rs.getInt(2) }); }, orderId);
        for (Object[] l : lines) {
            c.jdbc.update("UPDATE " + cat.table + " SET " + b.stockColumn + " = " + b.stockColumn + " + ? WHERE id = ?", l[1], l[0]);
        }
    }

    public static Map<String, Object> row(Ctx c, String entity, long id) {
        return c.store.find(c.vertical.entity(entity), id);
    }
}
