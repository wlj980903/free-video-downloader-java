package com.saveany.security;

import com.saveany.model.User;

public final class UserContext {

    private static final ThreadLocal<User> CURRENT = new ThreadLocal<User>();

    private UserContext() {
    }

    public static void set(User user) {
        CURRENT.set(user);
    }

    public static User get() {
        return CURRENT.get();
    }

    public static void clear() {
        CURRENT.remove();
    }
}
