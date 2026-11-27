package com.platform.kms.audit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/** Audit trail on logger "kms.audit". Never receives key material or plaintext. */
@Component
public class Audit {
    private static final Logger AUDIT = LoggerFactory.getLogger("kms.audit");

    public void log(String operation, String key, String detail) {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        String who = a == null ? "system" : a.getName();
        AUDIT.info("actor={} op={} key={} {}", clean(who), operation, clean(key), clean(detail));
    }

    private static String clean(String s) {
        return s == null ? "" : s.replaceAll("[\\r\\n]", "_");
    }
}
