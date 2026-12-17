package com.framehost.account.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.framehost.account.interceptor.CsrfRequestInterceptor;

// Registers account CSRF protection with Spring MVC.
@Configuration
public class CsrfConfig implements WebMvcConfigurer {

    private final CsrfRequestInterceptor csrfRequestInterceptor;

    public CsrfConfig(
            CsrfRequestInterceptor csrfRequestInterceptor
    ) {
        this.csrfRequestInterceptor = csrfRequestInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(csrfRequestInterceptor)
                .addPathPatterns(
                        "/api/auth/register",
                        "/api/auth/login",
                        "/api/auth/logout"
                );
    }
}
