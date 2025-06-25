package com.tadeasfort.reality_scraper.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "apartment_notifications", uniqueConstraints = @UniqueConstraint(columnNames = { "user_id",
        "apartment_id" }), indexes = {
                @Index(name = "idx_apartment_notification_user", columnList = "user_id"),
                @Index(name = "idx_apartment_notification_apartment", columnList = "apartment_id"),
                @Index(name = "idx_apartment_notification_sent_at", columnList = "sentAt")
        })
@Data
@NoArgsConstructor
public class ApartmentNotification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "apartment_id", nullable = false)
    private Apartment apartment;

    @CreationTimestamp
    @Column(name = "sent_at", nullable = false, updatable = false)
    private LocalDateTime sentAt;

    public ApartmentNotification(User user, Apartment apartment) {
        this.user = user;
        this.apartment = apartment;
    }
}