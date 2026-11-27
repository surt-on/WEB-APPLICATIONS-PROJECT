package com.minor.library;

import com.minor.library.config.AppConfig;
import com.minor.library.repository.BookRepository;
import com.minor.library.service.BorrowService;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import java.sql.SQLException;
import java.util.Scanner;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public class Main {
    public static void main(String[] args) {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext(AppConfig.class)) {
            BookRepository repository = context.getBean(BookRepository.class);
            BorrowService borrowService = context.getBean(BorrowService.class);
            Scanner sc = new Scanner(System.in);
            int choice;
            do {
                System.out.println("\n=== LIBRARY RESERVATION SYSTEM ===");
                System.out.println("1. Add book\n2. Register student\n3. Search books\n4. Borrow book\n5. Return book\n6. Borrowing history\n7. Waiting list\n8. Library report\n9. Test 5 concurrent requests\n0. Exit");
                System.out.print("Choice: ");
                choice = readInt(sc);
                try {
                    switch (choice) {
                        case 1 -> {
                            System.out.print("Book ID: "); int id = readInt(sc);
                            System.out.print("Title: "); String title = sc.nextLine();
                            System.out.print("Author: "); String author = sc.nextLine();
                            System.out.print("Category: "); String category = sc.nextLine();
                            System.out.print("Copies: "); int copies = readInt(sc);
                            if (copies < 1) System.out.println("Copies must be at least 1.");
                            else { repository.addBook(id, title, author, category, copies); System.out.println("Book added."); }
                        }
                        case 2 -> {
                            System.out.print("Student ID: "); int id = readInt(sc);
                            System.out.print("Student name: "); String name = sc.nextLine();
                            repository.registerStudent(id, name); System.out.println("Student registered.");
                        }
                        case 3 -> {
                            System.out.print("Search title/author: ");
                            var found = repository.searchBooks(sc.nextLine());
                            if (found.isEmpty()) System.out.println("No books found.");
                            else found.forEach(System.out::println);
                        }
                        case 4 -> {
                            System.out.print("Student ID: "); int student = readInt(sc);
                            System.out.print("Book ID: "); int book = readInt(sc);
                            System.out.println(borrowService.borrow(student, book));
                        }
                        case 5 -> {
                            System.out.print("Student ID: "); int student = readInt(sc);
                            System.out.print("Book ID: "); int book = readInt(sc);
                            System.out.println(borrowService.returnBook(student, book));
                        }
                        case 6 -> { System.out.print("Student ID: "); repository.showStudentHistory(readInt(sc)); }
                        case 7 -> repository.showWaitingList();
                        case 8 -> repository.report();
                        case 9 -> concurrentTest(sc, borrowService, repository);
                        case 0 -> System.out.println("Goodbye.");
                        default -> System.out.println("Choose a valid menu option.");
                    }
                } catch (SQLException e) {
                    System.out.println("Database error: " + e.getMessage());
                    System.out.println("Check MySQL is running and your database credentials are correct.");
                }
            } while (choice != 0);
        }
    }

    private static int readInt(Scanner sc) {
        while (!sc.hasNextInt()) { System.out.print("Enter a number: "); sc.next(); }
        int n = sc.nextInt(); sc.nextLine(); return n;
    }

    private static void concurrentTest(Scanner sc, BorrowService service, BookRepository repository) throws SQLException {
        System.out.print("Book ID for concurrency test: ");
        int bookId = readInt(sc);
        if (!repository.bookExists(bookId)) { System.out.println("Book not found."); return; }
        System.out.println("Enter five registered student IDs:");
        int[] ids = new int[5];
        Set<Integer> uniqueIds = new HashSet<>();
        for (int i = 0; i < 5; i++) {
            System.out.print("Student " + (i + 1) + ": ");
            ids[i] = readInt(sc);
            if (!uniqueIds.add(ids[i])) {
                System.out.println("Please enter five different student IDs.");
                return;
            }
        }
        ExecutorService pool = Executors.newFixedThreadPool(5);
        for (int id : ids) pool.submit(() -> {
            try { System.out.println("Student " + id + ": " + service.borrow(id, bookId)); }
            catch (SQLException e) { System.out.println("Student " + id + ": DB error - " + e.getMessage()); }
        });
        pool.shutdown();
        try { pool.awaitTermination(20, TimeUnit.SECONDS); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        System.out.println("Concurrent requests finished.");
    }
}
