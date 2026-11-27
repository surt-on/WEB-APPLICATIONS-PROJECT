package com.minor.library.service;

import org.springframework.stereotype.Component;

@Component("consoleNotification")
public class ConsoleNotification implements NotificationService {
    @Override
    public void notifyStudent(String message) {
        System.out.println("[Notification] " + message);
    }
}
