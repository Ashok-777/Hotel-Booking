package com.hotel.model;

import com.hotel.util.Args;
import com.hotel.util.Json;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** One line of a price breakdown or invoice. Amount is in minor units, negative for discounts. */
public final class PriceLine {
    private final String label;
    private final long amount;
    private final String kind;

    public PriceLine(String label, long amount, String kind) {
        this.label = label;
        this.amount = amount;
        this.kind = kind;
    }

    public String getLabel() {
        return label;
    }

    public long getAmount() {
        return amount;
    }

    public String getKind() {
        return kind;
    }

    public Map<String, Object> toMap() {
        return Json.obj("label", label, "amount", amount, "kind", kind);
    }

    public static PriceLine fromArgs(Args a) {
        return new PriceLine(a.str("label", ""), a.lng("amount", 0), a.str("kind", "base"));
    }

    public static List<Object> toList(List<PriceLine> lines) {
        List<Object> out = new ArrayList<>();
        for (PriceLine l : lines) {
            out.add(l.toMap());
        }
        return out;
    }

    public static List<PriceLine> fromList(Args a, String key) {
        List<PriceLine> out = new ArrayList<>();
        for (Args item : a.objects(key)) {
            out.add(fromArgs(item));
        }
        return out;
    }
}
