package org.example.router;

import org.example.routes.HealthRoute;
import org.example.routes.LoginRoute;
import org.example.routes.RegisterRoute;
import org.example.routes.UnknownRoute;
import org.example.routes.UsersRoute;

import java.lang.reflect.Constructor;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;


public class RequestRoutingContexts {

    private static final Map<String, Constructor> routesMap = new HashMap<>();
    private static final Constructor unknown = UnknownRoute.class.getConstructors()[0]; // reflection

    static {
        routesMap.put("health", HealthRoute.class.getConstructors()[0]);
        routesMap.put("users", UsersRoute.class.getConstructors()[0]);
        routesMap.put("register", RegisterRoute.class.getConstructors()[0]);
        routesMap.put("login", LoginRoute.class.getConstructors()[0]);
    }

    public static RequestRoute get(String path) {
        try {
            return (RequestRoute) Optional.ofNullable(routesMap.get(path)).orElse(unknown).newInstance(null);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }

    }
}
