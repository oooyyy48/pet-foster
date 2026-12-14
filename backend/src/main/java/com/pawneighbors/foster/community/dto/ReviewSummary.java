package com.pawneighbors.foster.community.dto;

import java.math.BigDecimal;

public record ReviewSummary(long total, long visible, BigDecimal averageStars, long pending,
                            long fiveStars, long fourStars, long threeStars, long twoStars, long oneStar) {
}
