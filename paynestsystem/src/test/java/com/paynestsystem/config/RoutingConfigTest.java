package com.paynestsystem.config;

import com.paynestsystem.providers.ProviderA;
import com.paynestsystem.providers.ProviderB;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RoutingConfigTest {

    private final RoutingConfig defaults = RoutingConfig.paynestDefaults();

    @Test
    void defaultsDeclareTieBreakAndFallbackOrder() {
        assertEquals(List.of(ProviderA.ID, ProviderB.ID), defaults.getProviderPriority());
        assertEquals(List.of(ProviderB.ID, ProviderA.ID), defaults.getFallbackOrder());
    }

    @Test
    void bankNamesAreNormalisedOnTheWayIn() {
        RoutingConfig config = defaults.toBuilder().supportedBanks(ProviderA.ID, " fnb ").build();

        assertTrue(config.supportedBanks(ProviderA.ID).contains("FNB"));
    }

    @Test
    void allSupportedBanksIsTheUnionOfEveryProvider() {
        assertTrue(defaults.allSupportedBanks().contains("TYMEBANK"));
        assertTrue(defaults.allSupportedBanks().contains("INVESTEC"));
        assertFalse(defaults.allSupportedBanks().contains("BANK_ZERO"));
    }

    @Test
    void configIsReadOnly() {
        assertThrows(UnsupportedOperationException.class, () -> defaults.getProviderPriority().add("X"));
        assertThrows(UnsupportedOperationException.class, () -> defaults.supportedBanks(ProviderA.ID).add("X"));
    }

    @Test
    void rejectsAProviderWithoutAnAmountBand() {
        RoutingConfig.Builder builder = RoutingConfig.builder()
                .providerPriority(ProviderA.ID)
                .supportedBanks(ProviderA.ID, "FNB")
                .providerLimit(ProviderA.ID, new BigDecimal("1000.00"));

        assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void rejectsABandThatGoesAboveTheProviderLimit() {
        RoutingConfig.Builder builder = defaults.toBuilder()
                .primaryAmountBand(ProviderA.ID, AmountBand.upTo(new BigDecimal("30000.00")));

        assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void rejectsAFallbackProviderThatIsNotInThePriorityList() {
        assertThrows(IllegalArgumentException.class,
                () -> defaults.toBuilder().fallbackOrder(ProviderB.ID, "PROVIDER_Z").build());
    }

    @Test
    void rejectsDuplicateProvidersInPriority() {
        assertThrows(IllegalArgumentException.class,
                () -> defaults.toBuilder().providerPriority(ProviderA.ID, ProviderB.ID, ProviderA.ID).build());
    }

    @Test
    void rejectsAConfiguredProviderMissingFromPriority() {
        assertThrows(IllegalArgumentException.class,
                () -> defaults.toBuilder().providerPriority(ProviderA.ID).fallbackOrder(ProviderA.ID).build());
    }

    @Test
    void amountBandRejectsAnInvertedRange() {
        assertThrows(IllegalArgumentException.class,
                () -> AmountBand.between(new BigDecimal("10.00"), new BigDecimal("5.00")));
    }

    @Test
    void riskConfigRejectsTiersInTheWrongOrder() {
        assertThrows(IllegalArgumentException.class, () -> new RiskConfig(
                new BigDecimal("50000.00"), new BigDecimal("10000.00"), Duration.ofMinutes(10), 3, 5));
        assertThrows(IllegalArgumentException.class, () -> new RiskConfig(
                new BigDecimal("10000.00"), new BigDecimal("50000.00"), Duration.ofMinutes(10), 5, 3));
        assertThrows(IllegalArgumentException.class, () -> new RiskConfig(
                new BigDecimal("10000.00"), new BigDecimal("50000.00"), Duration.ZERO, 3, 5));
    }
}
