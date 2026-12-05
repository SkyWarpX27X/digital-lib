package ua.fictionallibrary.digital_lib.bookorder;

import jakarta.persistence.*;
import ua.fictionallibrary.digital_lib.user.User;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "book_orders")
public class BookOrder {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;
    @Column(nullable = false)
    private String emailForDeliver;
    @Column(name = "book_id", nullable = false)
    private UUID bookId;
    @Column
    private boolean isOpen;
    @Column
    private String bookName;
    @Column
    private String bookAuthors;
    @Column(updatable = false)
    private Instant createdAt;

    public BookOrder() {}

    public BookOrder(User user, String emailForDeliver, UUID bookId, boolean isOpen) {
        this.user = user;
        this.emailForDeliver = emailForDeliver;
        this.bookId = bookId;
        this.isOpen = isOpen;
        this.createdAt = Instant.now();
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public UUID getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public String getEmailForDeliver() {
        return emailForDeliver;
    }

    public void setEmailForDeliver(String emailForDeliver) {
        this.emailForDeliver = emailForDeliver;
    }

    public UUID getBookId() {
        return bookId;
    }

    public boolean isOpen() {
        return isOpen;
    }

    public void setOpen(boolean open) {
        isOpen = open;
    }

    public String getBookName() {
        return bookName;
    }

    public String getBookAuthors() {
        return bookAuthors;
    }

    public void setBook(String bookName, String bookAuthors) {
        this.bookName = bookName;
        this.bookAuthors = bookAuthors;
    }
}
