package io.digisic.bank.platform.verticals;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import io.digisic.bank.platform.*;

/** DigiStream: a streaming service with plans, one subscription per user that can be paused, a watchlist and ratings. All titles are fictional. */
@Component
public class StreamingVertical implements VerticalModule {

    private final VerticalDef def = build();

    @Override
    public VerticalDef definition() { return def; }

    private static VerticalDef build() {
        VerticalDef v = new VerticalDef("streaming", "DigiStream", "Entertainment & media", "fa-play-circle", "#b71c1c", "#5c0a0a")
                .look("top", "stream", "storefront")
                .tagline("Subscribe, build a watchlist and rate what you watch")
                .intro("A streaming service demo: choose a plan, browse a fictional catalogue, build a watchlist, start watching (needs an active subscription) and leave ratings.")
                .highlight("Subscription plans", "Pause, resume or cancel", "Watchlist and progress", "Ratings update the catalogue score");

        v.entity(EntityDef.catalog("title", "ent_title", "Title", "Catalogue", "fa-film")
                .text("name", "Title").req().len(120)
                .select("content_type", "Type", "Movie", "Series", "Documentary", "Live event").req()
                .select("genre", "Genre", "Drama", "Comedy", "Thriller", "Sci-Fi", "Documentary", "Family", "Action", "Romance").req()
                .intf("release_year", "Year").range(1950, 2030)
                .select("age_rating", "Age rating", "U", "PG", "12", "15", "18")
                .intf("duration_min", "Minutes").range(1, 1000)
                .dec("score", "Score")
                .area("synopsis", "Synopsis").len(400).hide()
                .grid().title("name").subtitle("genre").badge("content_type")
                .search("name", "synopsis").facets("genre", "content_type")
                .list("name", "content_type", "genre", "release_year", "age_rating", "score")
                .cta("Add to watchlist", "fa-plus", "watchlist", "title_id").cta("Rate this title", "fa-star", "review", "title_id")
                .order("name"));

        v.entity(EntityDef.catalog("plan", "ent_plan", "Plan", "Plans", "fa-ticket")
                .text("name", "Plan").req().len(60)
                .money("price_monthly", "Per month").req()
                .intf("max_screens", "Screens").req().range(1, 10)
                .select("video_quality", "Quality", "SD", "HD", "4K").req()
                .flag("with_ads", "Includes ads").def("0")
                .area("description", "Description").len(300).hide()
                .grid().title("name").price("price_monthly").badge("video_quality")
                .list("name", "price_monthly", "max_screens", "video_quality", "with_ads")
                .cta("Subscribe", "fa-credit-card", "subscription", "plan_id").order("price_monthly"));

        v.entity(EntityDef.record("subscription", "ent_subscription", "Subscription", "Subscriptions", "fa-credit-card").view("cards")
                .statuses("ACTIVE", "PAUSED", "CANCELLED")
                .ref("plan_id", "Plan", "plan", "name").req()
                .select("payment_method", "Payment method", "Card", "PayPal", "Direct debit").req()
                .money("amount", "Monthly price").sys()
                .date("renews_on", "Renews on").sys()
                .list("plan_id", "amount", "renews_on", "payment_method", "status").revenue("amount").createLabel("Subscribe")
                .action("pause", "Pause", "fa-pause", "warning", "PAUSED", "ACTIVE")
                .action("resume", "Resume", "fa-play", "primary", "ACTIVE", "PAUSED")
                .action("cancel", "Cancel subscription", "fa-ban", "danger", "CANCELLED", "ACTIVE", "PAUSED"));

        v.entity(EntityDef.record("watchlist", "ent_watchlist", "Watchlist item", "Watchlist", "fa-list").view("cards")
                .statuses("TO_WATCH", "WATCHING", "WATCHED")
                .ref("title_id", "Title", "title", "name").req()
                .list("title_id", "status", "created_at").createLabel("Add to watchlist")
                .action("start", "Start watching", "fa-play", "primary", "WATCHING", "TO_WATCH")
                .action("finish", "Mark as watched", "fa-check", "success", "WATCHED", "WATCHING"));

        v.entity(EntityDef.record("review", "ent_review", "Rating", "Ratings", "fa-star").view("cards")
                .ref("title_id", "Title", "title", "name").req()
                .intf("stars", "Stars").req().range(1, 5)
                .area("review_text", "Your review").len(400)
                .list("title_id", "stars", "review_text", "created_at").createLabel("Rate a title"));

        v.kpi("Titles", "fa-film", "SELECT COUNT(*) FROM ent_title")
         .kpi("Active subscribers", "fa-users", "SELECT COUNT(*) FROM ent_subscription WHERE status = 'ACTIVE'")
         .kpiMoney("Monthly recurring revenue", "fa-money", "SELECT COALESCE(SUM(amount),0) FROM ent_subscription WHERE status = 'ACTIVE'")
         .myKpi("On my watchlist", "fa-list", "SELECT COUNT(*) FROM ent_watchlist WHERE username = ? AND status <> 'WATCHED'")
         .myKpi("Watched", "fa-check", "SELECT COUNT(*) FROM ent_watchlist WHERE username = ? AND status = 'WATCHED'");
        return v;
    }

    @Override
    public void beforeCreate(Ctx c, EntityDef e, Map<String, Object> v) {
        switch (e.key) {
            case "subscription" -> {
                Integer n = c.jdbc.queryForObject("SELECT COUNT(*) FROM ent_subscription WHERE username = ? AND status <> 'CANCELLED'", Integer.class, v.get("username"));
                if (n != null && n > 0) throw new PlatformException("You already have a subscription. Cancel it before choosing another plan.");
                Map<String, Object> plan = HookUtil.row(c, "plan", HookUtil.l(v.get("plan_id")));
                v.put("amount", HookUtil.round(HookUtil.bd(plan.get("price_monthly"))));
                v.put("renews_on", java.sql.Date.valueOf(LocalDate.now().plusDays(30)));
            }
            case "watchlist" -> {
                Integer n = c.jdbc.queryForObject("SELECT COUNT(*) FROM ent_watchlist WHERE username = ? AND title_id = ?", Integer.class, v.get("username"), v.get("title_id"));
                if (n != null && n > 0) throw new PlatformException("That title is already on your watchlist.");
            }
            default -> { }
        }
    }

    @Override
    public void beforeAction(Ctx c, EntityDef e, Map<String, Object> rec, EntityDef.Action a, Map<String, Object> sets) {
        if ("watchlist".equals(e.key) && "start".equals(a.key)) {
            Integer n = c.jdbc.queryForObject("SELECT COUNT(*) FROM ent_subscription WHERE username = ? AND status = 'ACTIVE'", Integer.class, rec.get("username"));
            if (n == null || n == 0) throw new PlatformException("You need an active subscription to watch. Subscribe or resume a paused plan first.");
        }
    }

    @Override
    public void afterCreate(Ctx c, EntityDef e, long id, Map<String, Object> v) {
        if ("review".equals(e.key))
            c.jdbc.update("UPDATE ent_title SET score = ROUND((COALESCE(score, 3) * 20 + ?) / 21, 2) WHERE id = ?", v.get("stars"), v.get("title_id"));
    }

    @Override
    public void seed(Seeder s) {
        Object[][] p = {
            { "Plan Basic with Ads", 4.99, 1, "HD", 1, "Watch on one screen, with short ad breaks." },
            { "Plan Standard", 9.99, 2, "HD", 0, "Two screens in HD, no ads." },
            { "Plan Premium", 14.99, 4, "4K", 0, "Four screens in 4K with downloads." },
            { "Plan Family Annual", 12.49, 5, "4K", 0, "Five profiles, 4K, billed monthly on an annual contract." },
        };
        for (Object[] r : p)
            s.add("plan", "name", r[0], "price_monthly", s.money((Double) r[1]), "max_screens", r[2], "video_quality", r[3], "with_ads", r[4], "description", r[5]);
        Object[][] t = {
            { "The Last Lighthouse", "Movie", "Drama", 2023, "12", 118, "A keeper and a stranded sailor share one stormy winter." },
            { "Orbit Nine", "Series", "Sci-Fi", 2024, "15", 52, "A mining crew on the edge of the solar system finds a signal." },
            { "Kitchen Wars", "Series", "Comedy", 2022, "PG", 30, "Rival restaurants share one kitchen and one budget." },
            { "Silent Harbour", "Series", "Thriller", 2024, "18", 58, "A detective returns to the town she swore never to see again." },
            { "Wild Rivers", "Documentary", "Documentary", 2021, "U", 90, "Following four rivers from source to sea." },
            { "Paper Planes", "Movie", "Family", 2023, "U", 96, "Two cousins build a flying machine from a school project." },
            { "Neon Pursuit", "Movie", "Action", 2022, "15", 124, "One night, one city and a courier who cannot stop." },
            { "Love in Transit", "Movie", "Romance", 2024, "12", 104, "Two strangers keep missing the same train." },
            { "The Archivist", "Series", "Drama", 2023, "12", 47, "A city records office hides a century of secrets." },
            { "Deep Field", "Documentary", "Documentary", 2024, "PG", 75, "What the newest telescopes are really seeing." },
            { "Laugh Track", "Series", "Comedy", 2021, "12", 25, "Behind the scenes of a failing sitcom." },
            { "Midnight Express Live", "Live event", "Drama", 2024, "12", 150, "A one-night live stage production, streamed worldwide." },
            { "Glass Cities", "Movie", "Sci-Fi", 2025, "12", 131, "Architects build a city that remembers everyone." },
            { "Backroad Bakers", "Series", "Family", 2023, "U", 28, "A travelling bakery and the villages it feeds." },
            { "Zero Hour", "Movie", "Thriller", 2022, "15", 109, "A negotiator has sixty minutes to change one decision." },
            { "Summit Fever", "Documentary", "Documentary", 2023, "PG", 82, "Amateur climbers and the mountain that humbled them." },
            { "Tide & Tune", "Series", "Romance", 2024, "12", 44, "A seaside band, one summer, too many secrets." },
            { "Iron Meridian", "Movie", "Action", 2025, "15", 116, "A rail heist across three borders." },
            { "Grandma's Garage", "Series", "Comedy", 2022, "PG", 22, "Three generations run a garage with no business plan." },
            { "The Quiet Archive", "Movie", "Drama", 2021, "12", 99, "A librarian finds letters that were never delivered." },
        };
        for (Object[] r : t)
            s.add("title", "name", r[0], "content_type", r[1], "genre", r[2], "release_year", r[3], "age_rating", r[4], "duration_min", r[5],
                    "score", s.money(3.4 + s.rnd.nextDouble() * 1.5), "synopsis", r[6]);
    }

    @Override
    public void seedUser(Seeder s, String u) {
        List<Map<String, Object>> plans = s.store.jdbc().queryForList("SELECT id, price_monthly FROM ent_plan ORDER BY price_monthly");
        List<Map<String, Object>> titles = s.store.jdbc().queryForList("SELECT id FROM ent_title ORDER BY id");
        if (plans.size() < 2 || titles.size() < 6) return;
        Map<String, Object> plan = plans.get(1);
        s.add("subscription", "username", u, "created_at", s.minutesAgo(60 * 24 * 75), "status", "ACTIVE", "plan_id", plan.get("id"),
                "amount", HookUtil.round(HookUtil.bd(plan.get("price_monthly"))), "renews_on", s.day(12), "payment_method", "Card");
        String[] st = { "WATCHED", "WATCHED", "WATCHING", "TO_WATCH", "TO_WATCH" };
        for (int i = 0; i < st.length; i++)
            s.add("watchlist", "username", u, "created_at", s.minutesAgo(60 * 24 * (20 - i * 3)), "status", st[i], "title_id", titles.get(i).get("id"));
        s.add("review", "username", u, "created_at", s.minutesAgo(60 * 24 * 14), "title_id", titles.get(0).get("id"), "stars", 5, "review_text", "Beautifully shot, loved the ending.");
        s.add("review", "username", u, "created_at", s.minutesAgo(60 * 24 * 6), "title_id", titles.get(1).get("id"), "stars", 4, "review_text", "Great start, a bit slow in the middle.");
    }
}
