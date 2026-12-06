package com.strongtoweronline.freight;

import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;

class FreightCalcEngineTest {

    @Test
    void computesDoeDieselFscDeterministically() {
        var fsc = FreightCalcEngine.calculateFuelSurcharge(5.474, 1.20, 6.5, 1000);
        assertEquals(new BigDecimal("0.6575"), fsc.fscPerMile());
        assertEquals(new BigDecimal("657.54"), fsc.totalFsc());
    }

    @Test
    void classifiesNmfcDocket2025AndOverhangRisk() {
        var ltl = FreightCalcEngine.classifyLtlDensity(500, 48, 40, 48, 1);
        assertEquals(new BigDecimal("9.38"), ltl.densityPcf());
        assertEquals(100.0, ltl.standard18Class());
        assertEquals(92.5, ltl.nmfc2025Class());
        assertTrue(ltl.overhang2InReclassRisk());
    }

    @Test
    void flagsTruthInLeasingViolations() {
        var audit = FreightCalcEngine.auditOwnerOperatorSettlement(5000, 80, 600, 50, 4800, false, false);
        assertTrue(audit.netSettlement().compareTo(BigDecimal.ZERO) < 0);
        assertEquals(4, audit.cfr376Flags().size());
    }
}
