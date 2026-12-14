package io.digisic.bank.controller.web;

import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ResponseBody;

import io.digisic.bank.platform.EntityDef;
import io.digisic.bank.platform.ProductArt;
import io.digisic.bank.platform.VerticalDef;
import io.digisic.bank.platform.VerticalRegistry;

/** Pictures for catalogue items: /img/{vertical}/{entity}/{id}.svg */
@Controller
public class WebProductImageController {

    @Autowired private VerticalRegistry registry;
    @Autowired private ProductArt art;
    @Autowired private JdbcTemplate jdbc;

    @GetMapping(value = "/img/{vk}/{ek}/{id}.svg")
    @ResponseBody
    public ResponseEntity<String> image(@PathVariable String vk, @PathVariable String ek, @PathVariable long id) {
        VerticalDef v = registry.get(vk);
        EntityDef e = v == null ? null : v.entity(ek);
        if (e == null || !art.supports(vk, ek)) return ResponseEntity.notFound().build();
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM " + e.table + " WHERE id = ?", id);
        if (rows.isEmpty()) return ResponseEntity.notFound().build();
        Map<String, Object> r = new java.util.HashMap<>();
        rows.get(0).forEach((k, val) -> r.put(k.toLowerCase(), val));
        Object name = r.get("name");
        if ("plan".equals(ek)) {
            long gb = r.get("data_gb") instanceof Number n ? n.longValue() : 0;
            boolean g5 = r.get("five_g") instanceof Number f && f.intValue() != 0;
            return svg(art.renderPlan(name == null ? "" : name.toString(), String.valueOf(r.get("plan_type")), gb, g5));
        }
        Object cat = r.get("category") != null ? r.get("category") : r.get("aisle");
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("image/svg+xml"))
                .cacheControl(CacheControl.maxAge(1, TimeUnit.HOURS).cachePublic())
                .body(art.render(name == null ? "" : name.toString(), cat == null ? "" : cat.toString()));
    }

    private static ResponseEntity<String> svg(String body) {
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("image/svg+xml"))
                .cacheControl(CacheControl.maxAge(1, TimeUnit.HOURS).cachePublic()).body(body);
    }
}
