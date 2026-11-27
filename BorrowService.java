package com.minor.library.service;

import com.minor.library.repository.BookRepository;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.sql.SQLException;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

@Service
public class BorrowService {
    private final BookRepository repository;
    private final FineService fineService;
    private final NotificationService notificationService;
    // Map gives each book its own lock; Queue mirrors FIFO waiting students during this run.
    private final Map<Integer, Object> bookLocks = new ConcurrentHashMap<>();
    private final Map<Integer, Queue<Integer>> waitingQueues = new ConcurrentHashMap<>();

    public BorrowService(BookRepository repository,
                         @Qualifier("regularFine") FineService fineService,
                         @Qualifier("consoleNotification") NotificationService notificationService) {
        this.repository = repository;
        this.fineService = fineService;
        this.notificationService = notificationService;
    }

    public String borrow(int studentId, int bookId) throws SQLException {
        Object lock = bookLocks.computeIfAbsent(bookId, id -> new Object());
        synchronized (lock) {
            if (!repository.studentExists(studentId)) return "Student ID not found. Register first.";
            if (!repository.bookExists(bookId)) return "Book ID not found.";
            String result = repository.borrowOrWait(studentId, bookId);
            if (result.contains("waiting list")) {
                waitingQueues.computeIfAbsent(bookId, id -> new ConcurrentLinkedQueue<>()).add(studentId);
            }
            notificationService.notifyStudent(result);
            return result;
        }
    }

    public String returnBook(int studentId, int bookId) throws SQLException {
        Object lock = bookLocks.computeIfAbsent(bookId, id -> new Object());
        synchronized (lock) {
            if (!repository.studentExists(studentId) || !repository.bookExists(bookId)) return "Invalid student or book ID.";
            String result = repository.returnBook(studentId, bookId);
            if (result.contains("allocated to waiting student")) {
                Queue<Integer> queue = waitingQueues.get(bookId);
                if (queue != null) queue.poll();
            }
            notificationService.notifyStudent(result);
            return result;
        }
    }

    public double calculateExampleFine(int overdueDays) {
        return fineService.calculateFine(overdueDays);
    }
}
