package com.minor.library.service;

import org.springframework.stereotype.Component;

@Component("regularFine")
public class RegularFineService implements FineService {
    @Override
    public double calculateFine(int overdueDays) {
        return Math.max(0, overdueDays) * 2.0;
    }
}
