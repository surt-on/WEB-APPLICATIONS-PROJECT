package com.minor.library.service;

import org.springframework.stereotype.Component;

@Component("studentFine")
public class StudentFineService implements FineService {
    @Override
    public double calculateFine(int overdueDays) {
        return Math.max(0, overdueDays) * 1.0;
    }
}
