package com.insurance.repository;

/** Count of rows grouped by a status column (claims by status, in the current use). */
public interface StatusCountProjection {

    String getStatus();

    long getCount();
}
