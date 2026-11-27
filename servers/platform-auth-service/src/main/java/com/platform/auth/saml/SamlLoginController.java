package com.platform.auth.saml;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Chooses the IdP: the login page links here; with a single IdP configured no choice is needed. */
@RestController
@ConditionalOnProperty(prefix = "platform.auth.saml", name = "enabled", havingValue = "true")
public class SamlLoginController {

    private final SamlProperties props;

    public SamlLoginController(SamlProperties props) {
        this.props = props;
    }

    @GetMapping("/login/saml")
    public void start(@RequestParam(required = false) String idp, HttpServletResponse res) throws IOException {
        String id = idp != null ? idp : props.getIdps().size() == 1 ? props.getIdps().keySet().iterator().next() : null;
        if (id == null || !props.getIdps().containsKey(id)) {
            res.sendError(HttpServletResponse.SC_BAD_REQUEST, "Unknown or missing idp");
            return;
        }
        res.sendRedirect("/saml2/authenticate/" + id);
    }
}
