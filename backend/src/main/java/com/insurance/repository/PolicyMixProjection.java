package com.insurance.repository;

import com.insurance.entity.PolicyCategory;

import java.math.BigDecimal;

public interface PolicyMixProjection {

    PolicyCategory getCategory();

    long getCount();

    BigDecimal getPremiumTotal();
}
