package com.swu.bizmindai.models;

import com.google.firebase.firestore.Exclude;

/** Data keuangan satu periode: users/{uid}/records/{id} */
public class BusinessRecord {
    public String id;
    public String periodLabel;
    public long revenue;
    public long variableCost;
    public long fixedCost;
    public long discountAmount;
    public String note;
    public long timestamp;

    public BusinessRecord() {
    }

    public BusinessRecord(String periodLabel, long revenue, long variableCost,
                          long fixedCost, long discountAmount, String note) {
        this.periodLabel = periodLabel;
        this.revenue = revenue;
        this.variableCost = variableCost;
        this.fixedCost = fixedCost;
        this.discountAmount = discountAmount;
        this.note = note;
        this.timestamp = System.currentTimeMillis();
    }

    @Exclude
    public long getTotalExpenses() {
        return variableCost + fixedCost + discountAmount;
    }

    @Exclude
    public long getProfit() {
        return revenue - getTotalExpenses();
    }

    @Exclude
    public double getMarginPercent() {
        if (revenue <= 0) return 0.0;
        return getProfit() * 100.0 / revenue;
    }
}
