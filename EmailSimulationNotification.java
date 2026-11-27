package com.minor.library.service;

import org.springframework.stereotype.Component;

@Component("emailNotification")
public class EmailSimulationNotification implements NotificationService {
    @Override
    public void notifyStudent(String message) {
        System.out.println("[Email simulation] " + message);
    }
}
