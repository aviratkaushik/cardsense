package com.sbic.spendwise.service;

import com.sbic.spendwise.enums.SpendCategory;
import org.springframework.stereotype.Service;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

@Service
public class HelperService {

    // Auto tag merchant to category
    public SpendCategory autoTag(String merchantName) {
        String m = merchantName.toLowerCase();

        if (m.contains("zomato")
                || m.contains("swiggy")
                || m.contains("dominos")
                || m.contains("kfc")
                || m.contains("mcdonalds")
                || m.contains("restaurant")
                || m.contains("cafe")
                || m.contains("food"))
            return SpendCategory.FOOD;

        if (m.contains("irctc")
                || m.contains("makemytrip")
                || m.contains("goibibo")
                || m.contains("airline")
                || m.contains("indigo")
                || m.contains("air india")
                || m.contains("uber")
                || m.contains("ola"))
            return SpendCategory.TRAVEL;

        if (m.contains("amazon")
                || m.contains("flipkart")
                || m.contains("myntra")
                || m.contains("ajio")
                || m.contains("nykaa")
                || m.contains("shopping"))
            return SpendCategory.SHOPPING;

        if (m.contains("petrol")
                || m.contains("diesel")
                || m.contains("hp")
                || m.contains("bpcl")
                || m.contains("indian oil")
                || m.contains("fuel"))
            return SpendCategory.FUEL;

        if (m.contains("apollo")
                || m.contains("medplus")
                || m.contains("hospital")
                || m.contains("clinic")
                || m.contains("pharma")
                || m.contains("health"))
            return SpendCategory.HEALTHCARE;

        if (m.contains("netflix")
                || m.contains("hotstar")
                || m.contains("prime")
                || m.contains("spotify")
                || m.contains("cinema")
                || m.contains("pvr")
                || m.contains("inox"))
            return SpendCategory.ENTERTAINMENT;

        if (m.contains("electricity")
                || m.contains("water bill")
                || m.contains("gas")
                || m.contains("internet")
                || m.contains("airtel")
                || m.contains("jio")
                || m.contains("vi"))
            return SpendCategory.UTILITIES;

        if (m.contains("school")
                || m.contains("college")
                || m.contains("university")
                || m.contains("udemy")
                || m.contains("coursera")
                || m.contains("fees"))
            return SpendCategory.EDUCATION;

        return SpendCategory.OTHER;
    }

    // Get current billing cycle — format: 2024-07
    public String getCurrentBillingCycle() {
        return LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM"));
    }

    // Calculate reward points — 2 pts per ₹100
    public int calculateRewardPoints(Double amount, int pointsPerHundred) {
        return (int)(amount / 100) * pointsPerHundred;
    }

    // Determine velocity status from utilization %
    public com.sbic.spendwise.enums.VelocityStatus
    resolveVelocityStatus(double utilization) {
        if (utilization >= 95)
            return com.sbic.spendwise.enums.VelocityStatus.CRITICAL;
        if (utilization >= 80)
            return com.sbic.spendwise.enums.VelocityStatus.WARNING;
        if (utilization >= 50)
            return com.sbic.spendwise.enums.VelocityStatus.MODERATE;

        return com.sbic.spendwise.enums.VelocityStatus.SAFE;
    }

    // Human-readable velocity message
    public String velocityMessage(com.sbic.spendwise.enums.VelocityStatus status, double utilization) {
        return switch (status) {
            case CRITICAL ->
                    "Critical: " + utilization +
                            "% of limit used. Transactions may be declined.";
            case WARNING ->
                    "Warning: " + utilization +
                            "% of limit used. Spend carefully.";
            case MODERATE ->
                    "Moderate: " + utilization +
                            "% of limit used. You're doing okay.";
            case SAFE ->
                    "Safe: Only " + utilization +
                            "% of limit used.";
        };
    }
}