package io.digisic.bank.platform;

import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.info.BuildProperties;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** Makes the build version available to every page as ${platformVersion} and ${platformBuilt}. */
@ControllerAdvice
public class PlatformInfoAdvice {

    @Autowired private BuildProperties build;

    @ModelAttribute("platformVersion")
    public String version() { return build.getVersion(); }

    @ModelAttribute("platformBuilt")
    public String built() {
        return build.getTime() == null ? "" : DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneOffset.UTC).format(build.getTime());
    }
}
