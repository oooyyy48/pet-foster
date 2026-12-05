package com.pawneighbors.foster.reporting;

import static org.assertj.core.api.Assertions.assertThat;

import com.pawneighbors.foster.finance.model.CommissionRule;
import java.math.BigDecimal;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CommissionRuleTest {
    @ParameterizedTest
    @CsvSource({"0.00,0.00", "0.07,0.01", "299.99,24.00", "300.00,24.00", "300.09,24.01",
            "400.00,30.00", "1000.00,66.00", "1000.13,66.01", "2000.00,106.00"})
    void roundsTheTotalAcrossMarginalTiers(String net, String expected) {
        var rule = new CommissionRule(1, new BigDecimal(".08"), new BigDecimal(".06"), new BigDecimal(".04"));
        assertThat(rule.commission(new BigDecimal(net))).isEqualByComparingTo(expected);
    }
}
