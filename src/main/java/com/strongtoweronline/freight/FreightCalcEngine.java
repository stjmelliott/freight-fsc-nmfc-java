package com.strongtoweronline.freight;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Deterministic zero-runtime-dependency Java 17 freight calculation library:
 * - DOE EIA-888 diesel fuel surcharge (FSC) peg scale
 * - Standard 18-tier & July 2025 NMFC Docket 2025-1 13-tier LTL density classification
 * - 49 CFR 376.12 Truth-in-Leasing owner-operator settlement audit
 *
 * Published by Strong Tower Consulting, LLC (https://strongtoweronline.com/).
 */
public final class FreightCalcEngine {

    public record FscResult(BigDecimal fscPerMile, BigDecimal totalFsc) {}

    public record LtlResult(
            BigDecimal densityPcf,
            double standard18Class,
            double nmfc2025Class,
            boolean overhang2InReclassRisk) {}

    public record SettlementAudit(
            BigDecimal grossPay,
            BigDecimal totalDeductions,
            BigDecimal netSettlement,
            BigDecimal deductionRatioPct,
            List<String> cfr376Flags) {}

    private static final double[][] STD_18 = {
        {50, 50}, {35, 55}, {30, 60}, {22.5, 65}, {15, 70}, {13.5, 77.5},
        {12, 85}, {10.5, 92.5}, {9, 100}, {8, 110}, {7, 125}, {6, 150},
        {5, 175}, {4, 200}, {3, 250}, {2, 300}, {1, 400}, {0, 500}
    };

    private static final double[][] DOCKET_2025 = {
        {50, 50}, {35, 55}, {30, 60}, {22.5, 65}, {15, 70}, {12, 77.5},
        {10.5, 85}, {9, 92.5}, {8, 100}, {6, 125}, {4, 150}, {2, 250}, {0, 400}
    };

    private FreightCalcEngine() {}

    public static FscResult calculateFuelSurcharge(double dieselPerGal, double basePeg, double mpg, double miles) {
        if (mpg <= 0 || dieselPerGal < 0 || basePeg < 0 || miles < 0) {
            throw new IllegalArgumentException("mpg must be positive and prices/miles non-negative");
        }
        double rawPerMile = Math.max(0.0, (dieselPerGal - basePeg) / mpg);
        BigDecimal perMile = BigDecimal.valueOf(rawPerMile).setScale(4, RoundingMode.HALF_UP);
        BigDecimal total = BigDecimal.valueOf(rawPerMile * miles).setScale(2, RoundingMode.HALF_UP);
        return new FscResult(perMile, total);
    }

    private static double lookup(double pcf, double[][] table) {
        for (double[] row : table) {
            if (pcf >= row[0]) return row[1];
        }
        return table[table.length - 1][1];
    }

    public static LtlResult classifyLtlDensity(double weightLbs, double lengthIn, double widthIn, double heightIn, int units) {
        if (weightLbs <= 0 || lengthIn <= 0 || widthIn <= 0 || heightIn <= 0 || units < 1) {
            throw new IllegalArgumentException("dimensions, weight, and handling units must be positive");
        }
        double totalWt = weightLbs * units;
        double cuFt = ((lengthIn * widthIn * heightIn) / 1728.0) * units;
        double pcf = totalWt / cuFt;
        double std = lookup(pcf, STD_18);
        double d25 = lookup(pcf, DOCKET_2025);
        double ohCuFt = (((lengthIn + 2.0) * (widthIn + 2.0) * heightIn) / 1728.0) * units;
        double ohClass = lookup(totalWt / ohCuFt, DOCKET_2025);
        boolean risk = ohClass > d25 || lengthIn > 48.0 || widthIn > 48.0 || heightIn > 84.0;
        return new LtlResult(BigDecimal.valueOf(pcf).setScale(2, RoundingMode.HALF_UP), std, d25, risk);
    }

    public static SettlementAudit auditOwnerOperatorSettlement(
            double linehaulGross,
            double carrierSplitPct,
            double billedFsc,
            double fscPassThroughPct,
            double fuelAndFixedDeductions,
            boolean itemizedChargebacksProvided,
            boolean escrowAccountingDisclosed) {
        double driverLinehaul = linehaulGross * (carrierSplitPct / 100.0);
        double driverFsc = billedFsc * (fscPassThroughPct / 100.0);
        double gross = driverLinehaul + driverFsc;
        double net = gross - fuelAndFixedDeductions;
        double ratio = gross > 0 ? (fuelAndFixedDeductions / gross) * 100.0 : 100.0;

        List<String> flags = new ArrayList<>();
        if (fscPassThroughPct < 100.0 && billedFsc > 0) {
            flags.add("49_CFR_376_12_D_PARTIAL_FSC_PASS_THROUGH");
        }
        if (!itemizedChargebacksProvided) {
            flags.add("49_CFR_376_12_H_MISSING_ITEMIZED_CHARGEBACKS");
        }
        if (!escrowAccountingDisclosed) {
            flags.add("49_CFR_376_12_K_MISSING_ESCROW_ACCOUNTING");
        }
        if (net < 0) {
            flags.add("NEGATIVE_NET_SETTLEMENT_DEFICIT");
        }

        return new SettlementAudit(
                BigDecimal.valueOf(gross).setScale(2, RoundingMode.HALF_UP),
                BigDecimal.valueOf(fuelAndFixedDeductions).setScale(2, RoundingMode.HALF_UP),
                BigDecimal.valueOf(net).setScale(2, RoundingMode.HALF_UP),
                BigDecimal.valueOf(ratio).setScale(2, RoundingMode.HALF_UP),
                flags);
    }
}
