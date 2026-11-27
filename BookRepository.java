package com.minor.library.repository;

import com.minor.library.model.Book;
import org.springframework.stereotype.Repository;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

@Repository
public class BookRepository {

    private Connection connect() throws SQLException {
        String url = System.getenv().getOrDefault("LIBRARY_DB_URL", "jdbc:mysql://localhost:3306/library_db?allowPublicKeyRetrieval=true&useSSL=false");
        String user = System.getenv().getOrDefault("LIBRARY_DB_USER", "root");
        String password = System.getenv().getOrDefault("LIBRARY_DB_PASSWORD", "Hello@1100");
        return DriverManager.getConnection(url, user, password);
    }

    public void addBook(int id, String title, String author, String category, int copies) throws SQLException {
        String sql = "INSERT INTO books(book_id,title,author,category,total_copies,available_copies) VALUES(?,?,?,?,?,?)";
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, id); ps.setString(2, title); ps.setString(3, author);
            ps.setString(4, category); ps.setInt(5, copies); ps.setInt(6, copies); ps.executeUpdate();
        }
    }

    public void registerStudent(int id, String name) throws SQLException {
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement("INSERT INTO students(student_id,name) VALUES(?,?)")) {
            ps.setInt(1, id); ps.setString(2, name); ps.executeUpdate();
        }
    }

    public boolean studentExists(int id) throws SQLException {
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement("SELECT 1 FROM students WHERE student_id=?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) { return rs.next(); }
        }
    }

    public boolean bookExists(int id) throws SQLException {
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement("SELECT 1 FROM books WHERE book_id=?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) { return rs.next(); }
        }
    }

    public List<Book> searchBooks(String keyword) throws SQLException {
        List<Book> list = new ArrayList<>();
        String sql = "SELECT * FROM books WHERE LOWER(title) LIKE ? OR LOWER(author) LIKE ? OR LOWER(category) LIKE ? ORDER BY available_copies DESC,title ASC";
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            String pattern = "%" + keyword.toLowerCase() + "%";
            ps.setString(1, pattern); ps.setString(2, pattern); ps.setString(3, pattern);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(new Book(rs.getInt("book_id"), rs.getString("title"), rs.getString("author"), rs.getString("category"), rs.getInt("total_copies"), rs.getInt("available_copies")));
            }
        }
        return list;
    }

    public String borrowOrWait(int studentId, int bookId) throws SQLException {
        try (Connection c = connect()) {
            c.setAutoCommit(false);
            try {
                int updated;
                try (PreparedStatement ps = c.prepareStatement("UPDATE books SET available_copies=available_copies-1 WHERE book_id=? AND available_copies>0")) {
                    ps.setInt(1, bookId); updated = ps.executeUpdate();
                }
                if (updated == 1) {
                    try (PreparedStatement ps = c.prepareStatement("INSERT INTO borrow_records(student_id,book_id,status) VALUES(?,?,'BORROWED')")) {
                        ps.setInt(1, studentId); ps.setInt(2, bookId); ps.executeUpdate();
                    }
                    c.commit();
                    return "Book borrowed successfully.";
                }
                try (PreparedStatement check = c.prepareStatement("SELECT 1 FROM waiting_requests WHERE student_id=? AND book_id=?")) {
                    check.setInt(1, studentId); check.setInt(2, bookId);
                    try (ResultSet rs = check.executeQuery()) {
                        if (rs.next()) { c.commit(); return "Student is already on this waiting list."; }
                    }
                }
                try (PreparedStatement ps = c.prepareStatement("INSERT INTO waiting_requests(student_id,book_id) VALUES(?,?)")) {
                    ps.setInt(1, studentId); ps.setInt(2, bookId); ps.executeUpdate();
                }
                c.commit();
                return "No copies available. Student added to waiting list.";
            } catch (SQLException e) {
                c.rollback(); throw e;
            } finally {
                c.setAutoCommit(true);
            }
        }
    }

    public String returnBook(int studentId, int bookId) throws SQLException {
        try (Connection c = connect()) {
            c.setAutoCommit(false);
            try {
                int changed;
                try (PreparedStatement ps = c.prepareStatement("UPDATE borrow_records SET status='RETURNED' WHERE student_id=? AND book_id=? AND status='BORROWED' ORDER BY record_id DESC LIMIT 1")) {
                    ps.setInt(1, studentId); ps.setInt(2, bookId); changed = ps.executeUpdate();
                }
                if (changed == 0) {
                    c.rollback();
                    return "No active borrowing record found for this student and book.";
                }

                Integer waitingStudent = null;
                int requestId = -1;
                try (PreparedStatement ps = c.prepareStatement("SELECT request_id,student_id FROM waiting_requests WHERE book_id=? ORDER BY request_id ASC LIMIT 1")) {
                    ps.setInt(1, bookId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) { requestId = rs.getInt("request_id"); waitingStudent = rs.getInt("student_id"); }
                    }
                }

                if (waitingStudent != null) {
                    try (PreparedStatement ps = c.prepareStatement("DELETE FROM waiting_requests WHERE request_id=?")) {
                        ps.setInt(1, requestId); ps.executeUpdate();
                    }
                    try (PreparedStatement ps = c.prepareStatement("INSERT INTO borrow_records(student_id,book_id,status) VALUES(?,?,'BORROWED')")) {
                        ps.setInt(1, waitingStudent); ps.setInt(2, bookId); ps.executeUpdate();
                    }
                    c.commit();
                    return "Book returned and allocated to waiting student ID " + waitingStudent + ".";
                } else {
                    try (PreparedStatement ps = c.prepareStatement("UPDATE books SET available_copies=available_copies+1 WHERE book_id=? AND available_copies<total_copies")) {
                        ps.setInt(1, bookId); ps.executeUpdate();
                    }
                    c.commit();
                    return "Book returned. Copy is now available.";
                }
            } catch (SQLException e) {
                c.rollback(); throw e;
            } finally {
                c.setAutoCommit(true);
            }
        }
    }

    public void showHistory() throws SQLException {
        String sql = "SELECT s.name,b.title,r.status,r.borrow_date FROM borrow_records r JOIN students s ON r.student_id=s.student_id JOIN books b ON r.book_id=b.book_id ORDER BY r.record_id";
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            while (rs.next()) System.out.println(rs.getString("name") + " | " + rs.getString("title") + " | " + rs.getString("status") + " | " + rs.getTimestamp("borrow_date"));
        }
    }

    public void showStudentHistory(int studentId) throws SQLException {
        String sql = "SELECT s.name,b.title,r.status,r.borrow_date FROM borrow_records r JOIN students s ON r.student_id=s.student_id JOIN books b ON r.book_id=b.book_id WHERE r.student_id=? ORDER BY r.record_id";
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, studentId);
            try (ResultSet rs = ps.executeQuery()) {
                boolean any = false;
                while (rs.next()) { any = true; System.out.println(rs.getString("name") + " | " + rs.getString("title") + " | " + rs.getString("status") + " | " + rs.getTimestamp("borrow_date")); }
                if (!any) System.out.println("No borrowing history for this student.");
            }
        }
    }

    public void showWaitingList() throws SQLException {
        String sql = "SELECT w.request_id,s.name,b.title,w.request_time FROM waiting_requests w JOIN students s ON w.student_id=s.student_id JOIN books b ON w.book_id=b.book_id ORDER BY w.request_id";
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            boolean any = false;
            while (rs.next()) { any = true; System.out.println(rs.getString("title") + " | " + rs.getString("name") + " | " + rs.getTimestamp("request_time")); }
            if (!any) System.out.println("Waiting list is empty.");
        }
    }

    public void report() throws SQLException {
        String sql = "SELECT COUNT(*) AS titles,COALESCE(SUM(total_copies),0) AS total,COALESCE(SUM(available_copies),0) AS available FROM books";
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            if (rs.next()) System.out.println("Book titles: " + rs.getInt("titles") + " | Total copies: " + rs.getInt("total") + " | Available: " + rs.getInt("available"));
        }
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM students"); ResultSet rs = ps.executeQuery()) {
            if (rs.next()) System.out.println("Registered students: " + rs.getInt(1));
        }
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement("SELECT status,COUNT(*) AS n FROM borrow_records GROUP BY status"); ResultSet rs = ps.executeQuery()) {
            while (rs.next()) System.out.println(rs.getString("status") + " records: " + rs.getInt("n"));
        }
    }
}
