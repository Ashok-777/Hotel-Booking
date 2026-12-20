package com.hotel.util;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Typed, validating reader over a parsed JSON object. */
public final class Args {
    private final Map<String, Object> map;

    public Args(Map<String, Object> map) {
        this.map = map == null ? new LinkedHashMap<String, Object>() : map;
    }

    @SuppressWarnings("unchecked")
    public static Args parse(String json) {
        if (json == null || json.trim().isEmpty()) {
            return new Args(null);
        }
        Object o = Json.parse(json);
        if (o instanceof Map) {
            return new Args((Map<String, Object>) o);
        }
        throw new ApiException("VALIDATION", "Request body must be a JSON object");
    }

    public Map<String, Object> raw() {
        return map;
    }

    public boolean has(String key) {
        return map.get(key) != null;
    }

    public String str(String key, String def) {
        Object v = map.get(key);
        if (v == null) {
            return def;
        }
        return String.valueOf(v).trim();
    }

    public String req(String key) {
        String v = str(key, null);
        if (v == null || v.isEmpty()) {
            throw new ApiException("VALIDATION", label(key) + " is required");
        }
        return v;
    }

    public long lng(String key, long def) {
        Object v = map.get(key);
        if (v == null) {
            return def;
        }
        if (v instanceof Number) {
            return ((Number) v).longValue();
        }
        try {
            return Long.parseLong(String.valueOf(v).trim());
        } catch (NumberFormatException e) {
            throw new ApiException("VALIDATION", label(key) + " must be a number");
        }
    }

    public long reqLong(String key) {
        if (!has(key)) {
            throw new ApiException("VALIDATION", label(key) + " is required");
        }
        return lng(key, 0);
    }

    public int integer(String key, int def) {
        return (int) lng(key, def);
    }

    public int reqInt(String key) {
        return (int) reqLong(key);
    }

    public boolean bool(String key, boolean def) {
        Object v = map.get(key);
        if (v == null) {
            return def;
        }
        if (v instanceof Boolean) {
            return (Boolean) v;
        }
        return "true".equalsIgnoreCase(String.valueOf(v));
    }

    @SuppressWarnings("unchecked")
    public List<Object> list(String key) {
        Object v = map.get(key);
        if (v instanceof List) {
            return (List<Object>) v;
        }
        return new ArrayList<>();
    }

    @SuppressWarnings("unchecked")
    public List<Args> objects(String key) {
        List<Args> out = new ArrayList<>();
        for (Object o : list(key)) {
            if (o instanceof Map) {
                out.add(new Args((Map<String, Object>) o));
            }
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    public Args sub(String key) {
        Object v = map.get(key);
        if (v instanceof Map) {
            return new Args((Map<String, Object>) v);
        }
        return new Args(null);
    }

    public List<String> strings(String key) {
        List<String> out = new ArrayList<>();
        for (Object o : list(key)) {
            if (o != null) {
                String s = String.valueOf(o).trim();
                if (!s.isEmpty()) {
                    out.add(s);
                }
            }
        }
        return out;
    }

    private static String label(String key) {
        return Character.toUpperCase(key.charAt(0)) + key.substring(1);
    }
}
