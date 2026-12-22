package org.mhh.config;

import jakarta.servlet.http.*;
import org.mhh.auth.ApiFailure;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;
import java.util.*;

final class CredentialPolicy implements HandlerInterceptor {
    private static final String ROOT = "/api/v1/workspaces";
    private static final String KEY = "X-Workspace-Key";
    private static final String LINK = "X-Management-Token";
    private static final String AUTH = "Authorization";

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String path = String.valueOf(request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE));
        Set<String> supplied = new HashSet<>();
        for (String name : List.of(AUTH, KEY, LINK, "X-Moderator-Token")) {
            var values = Collections.list(request.getHeaders(name));
            if (values.isEmpty()) continue;
            if (values.size() > 1 || values.get(0).contains(",")) throw conflict();
            supplied.add(name);
        }
        boolean membership = path.equals(ROOT + "/me/links/{code}");
        boolean claim = path.equals(ROOT + "/claim");
        if (supplied.contains(AUTH) && request.getUserPrincipal() == null)
            throw new ApiFailure(401, "INVALID_TOKEN");
        if (supplied.size() > 1 && !(claim && supplied.equals(Set.of(AUTH,KEY)))
                && !(membership && supplied.equals(Set.of(KEY,LINK)))) throw conflict();
        if (supplied.contains(AUTH) && (path.startsWith(ROOT + "/me")
                || path.equals("/api/v1/urls") && request.getMethod().equals("POST")))
            throw new ApiFailure(400, "WORKSPACE_CONTEXT_REQUIRED");
        if (supplied.contains(KEY) && !(claim || path.startsWith(ROOT + "/me")
                || path.equals("/api/v1/urls") && request.getMethod().equals("POST")))
            throw new ApiFailure(403, "INVALID_WORKSPACE_CREDENTIALS");
        return true;
    }

    private ApiFailure conflict() { return new ApiFailure(400, "CONFLICTING_CREDENTIALS"); }
}
