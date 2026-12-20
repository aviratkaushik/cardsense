package com.cardsense.spendwise.enums;

public enum VelocityStatus {
    SAFE,       // under 50% limit used
    MODERATE,   // 50-80% limit used
    WARNING,    // 80-95% limit used
    CRITICAL    // above 95% limit used
}
