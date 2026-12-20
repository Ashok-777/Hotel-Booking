package com.hotel.service;

import com.hotel.model.PriceLine;
import com.hotel.util.Json;
import java.util.List;
import java.util.Map;

/** The result of pricing a stay: itemised lines and the final total (all minor units). */
public final class Quote {
    private final int nights;
    private final List<PriceLine> lines;
    private final long net;
    private final long tax;
    private final long total;
    private final boolean gapDeal;
    private final int minRoomsLeft;
    private final int weekendNights;
    private final int highDemandNights;
    private final long gapSavings;

    public Quote(int nights, List<PriceLine> lines, long net, long tax, long total, boolean gapDeal, int minRoomsLeft,
            int weekendNights, int highDemandNights, long gapSavings) {
        this.nights = nights;
        this.lines = lines;
        this.net = net;
        this.tax = tax;
        this.total = total;
        this.gapDeal = gapDeal;
        this.minRoomsLeft = minRoomsLeft;
        this.weekendNights = weekendNights;
        this.highDemandNights = highDemandNights;
        this.gapSavings = gapSavings;
    }

    public int getNights() {
        return nights;
    }

    public List<PriceLine> getLines() {
        return lines;
    }

    public long getNet() {
        return net;
    }

    public long getTax() {
        return tax;
    }

    public long getTotal() {
        return total;
    }

    public boolean isGapDeal() {
        return gapDeal;
    }

    public int getMinRoomsLeft() {
        return minRoomsLeft;
    }

    public long getGapSavings() {
        return gapSavings;
    }

    public Map<String, Object> toMap() {
        return Json.obj("nights", nights, "lines", PriceLine.toList(lines), "net", net, "tax", tax, "total", total,
                "perNight", nights == 0 ? 0 : total / nights, "gapDeal", gapDeal, "gapSavings", gapSavings,
                "minRoomsLeft", minRoomsLeft, "weekendNights", weekendNights, "highDemandNights", highDemandNights);
    }
}
