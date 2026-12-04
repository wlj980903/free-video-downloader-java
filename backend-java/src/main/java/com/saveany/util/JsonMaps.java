package com.saveany.util;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public final class JsonMaps {

    private JsonMaps() {
    }

    public static Map<String, Object> of(Object... kv) {
        if (kv.length % 2 != 0) {
            throw new IllegalArgumentException("kv must be even");
        }
        Map<String, Object> map = new LinkedHashMap<String, Object>();
        for (int i = 0; i < kv.length; i += 2) {
            map.put(String.valueOf(kv[i]), kv[i + 1]);
        }
        return map;
    }

    public static Map<String, Object> success(Object data) {
        return of("success", true, "data", data);
    }

    public static Map<String, Object> empty() {
        return Collections.emptyMap();
    }
}
