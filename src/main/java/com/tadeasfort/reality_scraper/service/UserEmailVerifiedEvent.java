package com.tadeasfort.reality_scraper.service;

import org.springframework.context.ApplicationEvent;

public class UserEmailVerifiedEvent extends ApplicationEvent {
    private final Long userId;

    public UserEmailVerifiedEvent(Object source, Long userId) {
        super(source);
        this.userId = userId;
    }

    public Long getUserId() {
        return userId;
    }
}