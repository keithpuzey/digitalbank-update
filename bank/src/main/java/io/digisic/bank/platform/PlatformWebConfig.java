package io.digisic.bank.platform;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class PlatformWebConfig implements WebMvcConfigurer {

    @Autowired private MyDemoAccess access;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new MyDemoAccessInterceptor(access))
                .addPathPatterns("/my-demo", "/my-demo/**", "/api/v1/my-demo", "/api/v1/my-demo/**")
                .excludePathPatterns("/my-demo/access", "/my-demo/request");
    }
}
