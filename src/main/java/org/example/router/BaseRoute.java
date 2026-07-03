package org.example.router;

import org.example.auth.AuthInfo;

public abstract class BaseRoute implements RequestRoute {

    protected AuthInfo authInfo;

    @Override
    public void setAuthInfo(AuthInfo authInfo) {
        this.authInfo = authInfo;
    }

    @Override
    public AuthInfo getAuthInfo() {
        return authInfo;
    }
}
