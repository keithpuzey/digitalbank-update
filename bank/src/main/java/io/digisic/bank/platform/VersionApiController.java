package io.digisic.bank.platform;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.info.BuildProperties;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** GET /api/v1/version (public): which build is running. Handy for apps, scripts and support. */
@RestController
public class VersionApiController {

    @Autowired private BuildProperties build;

    @GetMapping("/api/v1/version")
    public Map<String, Object> version() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", build.getName());
        m.put("version", build.getVersion());
        m.put("built", build.getTime() == null ? null : build.getTime().toString());
        return m;
    }
}
