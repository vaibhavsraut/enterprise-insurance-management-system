package com.insurance.repository;

import java.math.BigDecimal;

public interface MonthlyTotalProjection {

    String getMonth();

    BigDecimal getTotal();
}
