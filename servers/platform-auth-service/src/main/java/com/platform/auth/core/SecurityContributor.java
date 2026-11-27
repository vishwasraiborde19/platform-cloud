package com.platform.auth.core;

import org.springframework.security.config.annotation.web.builders.HttpSecurity;

/** Lets a model add its own servlet-filter wiring (e.g. SAML) to the shared filter chain without touching it. */
public interface SecurityContributor {
    void contribute(HttpSecurity http) throws Exception;
}
